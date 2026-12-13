package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

import br.com.srportto.gestaocomprovantescommand.domain.port.in.ClonarModeloUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesVariaveis;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * Atomicidade do clone (design D4, spec "Falha no meio do clone"): a falha na cópia das associações variáveis, depois
 * de o template estrutural já ter sido criado e copiado, não pode deixar template nem modelo novo. Usa a transação
 * real ({@code TransacaoSpring}) e o adaptador JPA real; só a cópia variável é espiada para lançar.
 */
class ClonagemAtomicidadeTest extends IntegracaoPersistencia {

    @Autowired
    ClonarModeloUseCase clonar;

    @MockitoSpyBean
    TemplatesVariaveis variaveis;

    private static long modelos() {
        return Admin.numero("SELECT count(*) FROM catalogo.modelo");
    }

    private static long estruturais() {
        return Admin.numero("SELECT count(*) FROM catalogo.template_estrutural");
    }

    private static long variaveis() {
        return Admin.numero("SELECT count(*) FROM catalogo.template_variavel");
    }

    private static long copiasEstruturais() {
        return Admin.numero("SELECT count(*) FROM catalogo.template_estrutural WHERE nome_template = "
                + "'Estrutura PIX v2 (cópia v4)'");
    }

    private static ClonarModeloUseCase.Comando comando() {
        return new ClonarModeloUseCase.Comando(UUID.randomUUID().toString(), "COMPPIX", 2, null);
    }

    @Test
    @DisplayName("Falha na cópia das associações variáveis: nenhum template nem modelo novo permanece")
    void falhaNaCopiaVariavelNaoDeixaNada() {
        long modelosAntes = modelos();
        long estruturaisAntes = estruturais();
        long variaveisAntes = variaveis();
        doThrow(new IllegalStateException("falha injetada na cópia variável"))
                .when(variaveis).copiarAssociacoes(any(), any());
        try {
            assertThrows(IllegalStateException.class, () -> clonar.clonar(comando()));
            verify(variaveis).copiarAssociacoes(any(), any());
            assertEquals(modelosAntes, modelos());
            assertEquals(estruturaisAntes, estruturais());
            assertEquals(variaveisAntes, variaveis());
            assertEquals(0L, copiasEstruturais());
            assertEquals(3L, Admin.numero("SELECT count(*) FROM catalogo.modelo WHERE id_modelo = 'COMPPIX'"));
        } finally {
            doCallRealMethod().when(variaveis).copiarAssociacoes(any(), any());
        }
    }

    @Test
    @DisplayName("Depois da falha, a mesma versão continua livre: o clone seguinte cria a v4 de verdade")
    void versaoNaoFicaConsumida() {
        doThrow(new IllegalStateException("falha injetada na cópia variável"))
                .when(variaveis).copiarAssociacoes(any(), any());
        assertThrows(IllegalStateException.class, () -> clonar.clonar(comando()));
        doCallRealMethod().when(variaveis).copiarAssociacoes(any(), any());
        try {
            var criado = clonar.clonar(comando());
            assertEquals("/modelos/COMPPIX/versoes/4", criado.location());
        } finally {
            // modelo antes dos templates; associações antes da raiz (FK RESTRICT)
            Admin.executar("DELETE FROM catalogo.modelo WHERE id_modelo = 'COMPPIX' AND versao = 4");
            Admin.executar("DELETE FROM catalogo.template_estrutural_campo WHERE id_template_estrutural IN "
                    + "(SELECT id_template_estrutural FROM catalogo.template_estrutural "
                    + "WHERE nome_template = 'Estrutura PIX v2 (cópia v4)')");
            Admin.executar("DELETE FROM catalogo.template_estrutural WHERE nome_template = "
                    + "'Estrutura PIX v2 (cópia v4)'");
            Admin.executar("DELETE FROM catalogo.template_variavel_campo WHERE id_template_variavel IN "
                    + "(SELECT id_template_variavel FROM catalogo.template_variavel "
                    + "WHERE nome_template = 'Variáveis PIX v2 (cópia v4)')");
            Admin.executar("DELETE FROM catalogo.template_variavel WHERE nome_template = "
                    + "'Variáveis PIX v2 (cópia v4)'");
        }
    }
}
