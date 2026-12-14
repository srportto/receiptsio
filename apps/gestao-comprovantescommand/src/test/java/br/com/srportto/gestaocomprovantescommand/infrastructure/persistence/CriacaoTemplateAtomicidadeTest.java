package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

import br.com.srportto.gestaocomprovantescommand.domain.port.in.CriarTemplateUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesEstruturais;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * Atomicidade da criação com cópia (design D3, requisito "Criar template"): a falha na cópia das associações, depois
 * de o template novo ter sido gravado, não pode deixar template nem chave de idempotência. Mesmo molde de
 * {@link ClonagemAtomicidadeTest}: transação real e adaptador JPA real; só a cópia é espiada para lançar.
 */
class CriacaoTemplateAtomicidadeTest extends IntegracaoPersistencia {

    private static final String ROTA = "POST /templates-estruturais";

    @Autowired
    @Qualifier("criarTemplateEstruturalUseCase")
    CriarTemplateUseCase criar;

    @MockitoSpyBean
    TemplatesEstruturais estruturais;

    private static long templates() {
        return Admin.numero("SELECT count(*) FROM catalogo.template_estrutural");
    }

    private static long chaves(String chave) {
        return Admin.numero("SELECT count(*) FROM catalogo.chave_idempotencia WHERE rota = ? AND chave = ?", ROTA,
                chave);
    }

    @Test
    @DisplayName("Falha na cópia das associações: nenhum template novo nem chave de idempotência permanece")
    void falhaNaCopiaNaoDeixaNada() {
        String chave = UUID.randomUUID().toString();
        String nome = "Copia atomicidade " + UUID.randomUUID();
        String origem = Admin.valor("SELECT id_template_estrutural::text FROM catalogo.modelo "
                + "WHERE id_modelo = 'COMPPIX' AND versao = 2").toString();
        long templatesAntes = templates();
        doThrow(new IllegalStateException("falha injetada na cópia estrutural"))
                .when(estruturais).copiarAssociacoes(any(), any());
        try {
            assertThrows(IllegalStateException.class,
                    () -> criar.criar(new CriarTemplateUseCase.Comando(chave, nome, null, origem)));
            verify(estruturais).copiarAssociacoes(any(), any());
            assertEquals(templatesAntes, templates());
            assertEquals(0L, Admin.numero("SELECT count(*) FROM catalogo.template_estrutural WHERE nome_template = ?",
                    nome));
            assertEquals(0L, chaves(chave));
        } finally {
            doCallRealMethod().when(estruturais).copiarAssociacoes(any(), any());
        }
    }
}
