package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;

import br.com.srportto.gestaocomprovantescommand.BancoDeTeste;
import br.com.srportto.gestaocomprovantescommand.domain.model.comprovante.NovoComprovante;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ChaveIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdModelo;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ReferenciaInexistenteException;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Versao;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * Gravação de comprovantes no banco real (design D3 e D8): a linha é conferida pela conexão de superusuário, já que a
 * role de escrita não tem SELECT em {@code comprovantes.comprovante}. O seed do banco traz o COMPPIX v2 (ATIVO), usado
 * como par (id_modelo, versao) válido para a chave estrangeira.
 */
class ComprovantesJdbcTest extends IntegracaoPersistencia {

    private static final String UUID_EXEMPLO = "019ac9a0-7b7e-7000-8000-1b4f8b3a1c2d";
    private static final ChaveModelo CHAVE_VALIDA = new ChaveModelo(new IdModelo("COMPPIX"), new Versao(2));

    @Autowired
    ComprovantesJdbc comprovantes;
    @Autowired
    Transacao transacao;

    @MockitoSpyBean
    ChavesIdempotenciaJdbc chaves;

    private static Map<String, Object> valores() {
        var valores = new LinkedHashMap<String, Object>();
        valores.put("id_transacao", UUID_EXEMPLO);
        valores.put("chave_pix_recebedor", "fulano@exemplo.com");
        valores.put("valor", "12.34");
        valores.put("numero_lote", 7);
        return valores;
    }

    private static Map<String, String> indexadores() {
        var indexadores = new LinkedHashMap<String, String>();
        indexadores.put("1", UUID_EXEMPLO);
        indexadores.put("2", "fulano@exemplo.com");
        return indexadores;
    }

    private static long totalDeComprovantes(UUID id) {
        return Admin.numero("SELECT count(*) FROM comprovantes.comprovante WHERE id_comprovante = ?", id);
    }

    @Test
    @DisplayName("Grava valores e indexadores como jsonb (posição como chave, valor como texto) e devolve id e instante do banco")
    void gravaComposicaoComoJsonb() {
        var novo = new NovoComprovante(CHAVE_VALIDA, valores(), indexadores());
        var gravado = transacao.executar(() -> comprovantes.gravar(novo));
        try {
            assertNotNull(gravado.idComprovante());
            assertEquals(1L, totalDeComprovantes(gravado.idComprovante()));

            // indexadores: posição como chave do objeto e valor SEMPRE texto (design D3)
            assertEquals(UUID_EXEMPLO, Admin.valor(
                    "SELECT indexadores ->> '1' FROM comprovantes.comprovante WHERE id_comprovante = ?",
                    gravado.idComprovante()));
            assertEquals("string", Admin.valor(
                    "SELECT jsonb_typeof(indexadores -> '1') FROM comprovantes.comprovante WHERE id_comprovante = ?",
                    gravado.idComprovante()));

            // valores: cada um na forma do seu tipo (texto decimal, número inteiro)
            assertEquals("12.34", Admin.valor(
                    "SELECT valores ->> 'valor' FROM comprovantes.comprovante WHERE id_comprovante = ?",
                    gravado.idComprovante()));
            assertEquals("string", Admin.valor(
                    "SELECT jsonb_typeof(valores -> 'valor') FROM comprovantes.comprovante WHERE id_comprovante = ?",
                    gravado.idComprovante()));
            assertEquals("number", Admin.valor(
                    "SELECT jsonb_typeof(valores -> 'numero_lote') FROM comprovantes.comprovante WHERE id_comprovante = ?",
                    gravado.idComprovante()));

            // data_hora_emissao: o instante é do banco (now()), devolvido pelo adaptador. O JDBC do admin entrega
            // Timestamp (milissegundos), então a comparação é truncada ao milissegundo.
            var persistido = ((Timestamp) Admin.valor(
                    "SELECT data_hora_emissao FROM comprovantes.comprovante WHERE id_comprovante = ?",
                    gravado.idComprovante())).toInstant().truncatedTo(ChronoUnit.MILLIS);
            assertEquals(gravado.dataHoraEmissao().toInstant().truncatedTo(ChronoUnit.MILLIS), persistido);

            // a role de escrita não tem SELECT: quem confere é o superusuário (privilégio mínimo, design D6)
            var negada = assertThrows(SQLException.class, () -> {
                try (var conexao = BancoDeTeste.conexaoEscrita(); var comando = conexao.createStatement()) {
                    comando.executeQuery("SELECT 1 FROM comprovantes.comprovante");
                }
            });
            assertEquals("42501", negada.getSQLState());
        } finally {
            Admin.executar("DELETE FROM comprovantes.comprovante WHERE id_comprovante = ?", gravado.idComprovante());
        }
    }

    @Test
    @DisplayName("Chave estrangeira bloqueia comprovante de par (id_modelo, versao) inexistente (SQLSTATE 23503)")
    void chaveEstrangeiraBloqueiaParInexistente() {
        // A porta Transacao traduz o SQLSTATE 23503 para ReferenciaInexistenteException (rede do banco, design D6).
        var inexistente = new ChaveModelo(new IdModelo("COMPPIX"), new Versao(999));
        assertThrows(ReferenciaInexistenteException.class, () -> transacao.executar(
                () -> comprovantes.gravar(new NovoComprovante(inexistente, valores(), indexadores()))));
    }

    @Test
    @DisplayName("Falha na gravação da idempotência não deixa comprovante órfão (mesma transação)")
    void falhaNaIdempotenciaNaoDeixaComprovanteOrfao() {
        String rota = "TESTE /comprovantes-atomicidade";
        String valorChave = "k-" + UUID.randomUUID();
        var chave = new ChaveIdempotencia(rota, valorChave);
        var resposta = new RespostaCriacao(201, "/comprovantes/x", null, "{}");
        var id = new AtomicReference<UUID>();
        doThrow(new IllegalStateException("falha injetada na idempotência")).when(chaves).gravarResposta(any(), any());
        try {
            var falha = assertThrows(IllegalStateException.class, () -> transacao.executar(() -> {
                chaves.reservar(chave, "hash");
                id.set(comprovantes.gravar(new NovoComprovante(CHAVE_VALIDA, valores(), indexadores())).idComprovante());
                chaves.gravarResposta(chave, resposta);
                return null;
            }));
            assertEquals("falha injetada na idempotência", falha.getMessage());
            assertNotNull(id.get());
            assertEquals(0L, totalDeComprovantes(id.get()));
            assertEquals(0L, Admin.numero("SELECT count(*) FROM catalogo.chave_idempotencia WHERE rota = ? AND chave = ?",
                    rota, valorChave));
        } finally {
            doCallRealMethod().when(chaves).gravarResposta(any(), any());
            if (id.get() != null) {
                Admin.executar("DELETE FROM comprovantes.comprovante WHERE id_comprovante = ?", id.get());
            }
        }
    }

}