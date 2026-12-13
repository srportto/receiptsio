package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.Modelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.NovoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Versao;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Modelos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Criação de versões serializada por idModelo (design D2): o advisory lock da porta {@link Modelos} faz duas
 * criações simultâneas do mesmo idModelo gravarem em sequência, cada uma vendo a versão que a outra acabou de gravar.
 */
class ConcorrenciaCriacaoModeloTest extends IntegracaoPersistencia {

    @Autowired
    Modelos modelos;
    @Autowired
    Transacao transacao;

    /** Mesmo caminho que o clone usará: lock + max + próxima versão + INSERT, numa transação só. */
    private int criarProximaVersao(String idModelo) {
        return transacao.executar(() -> {
            IdModelo id = new IdModelo(idModelo);
            Integer maior = modelos.travarEObterMaiorVersao(id).map(Versao::valor).orElse(null);
            ChaveModelo chave = new ChaveModelo(id, Versao.proxima(maior));
            Modelo criado = modelos.criar(chave, new NovoModelo(id, new Descricao("Versão de teste"), null, null));
            return criado.chave().versao().valor();
        });
    }

    private static void aguardar(CountDownLatch trava) {
        try {
            if (!trava.await(15, TimeUnit.SECONDS)) {
                throw new IllegalStateException("trava não liberada");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    @Test
    @Timeout(60)
    @DisplayName("Duas threads criando a próxima versão de COMPPIX ao mesmo tempo: versões 4 e 5, sem erro de PK")
    void duasVersoesAoMesmoTempo() throws Exception {
        assertEquals(3L, Admin.numero("SELECT max(versao) FROM catalogo.modelo WHERE id_modelo = 'COMPPIX'"));
        var largar = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> tarefa = () -> {
                aguardar(largar);
                return criarProximaVersao("COMPPIX");
            };
            var primeira = executor.submit(tarefa);
            var segunda = executor.submit(tarefa);
            largar.countDown();
            List<Integer> versoes = List.of(primeira.get(20, TimeUnit.SECONDS), segunda.get(20, TimeUnit.SECONDS));

            assertEquals(Set.of(4, 5), new HashSet<>(versoes));
            assertEquals(2L, Admin.numero("SELECT count(*) FROM catalogo.modelo WHERE id_modelo = 'COMPPIX' "
                    + "AND versao IN (4, 5) AND situacao = 'RASCUNHO'"));
        } finally {
            executor.shutdownNow();
            Admin.executar("DELETE FROM catalogo.modelo WHERE id_modelo = 'COMPPIX' AND versao IN (4, 5)");
        }
    }
}
