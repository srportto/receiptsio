package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.domain.exception.VersaoDesatualizadaException;
import br.com.srportto.gestaocomprovantescommand.domain.model.Alteracao;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AlteracaoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.NovoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Nome;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Ordem;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesEstruturais;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesVariaveis;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Concorrência otimista determinística (D11): T1 lê o template e para; T2 lê, grava e confirma; T1 continua e grava a
 * partir da versão que leu. T1 precisa perder com {@link VersaoDesatualizadaException} (412), nunca com conflito de
 * banco (409) nem sobrescrevendo T2 — inclusive quando os dois incluem o MESMO campo (a PK da associação não é
 * deferida: se a coleção fosse gravada antes de conferir a versão da raiz, T1 bateria na PK e daria 409).
 */
class ConcorrenciaTransacoesTest extends IntegracaoPersistencia {

    @Autowired
    TemplatesEstruturais estruturais;
    @Autowired
    TemplatesVariaveis variaveis;
    @Autowired
    Transacao transacao;

    private static IdCampo campo(String nome) {
        return new IdCampo(Admin.numero("SELECT min(id_campo) FROM catalogo.campo WHERE nome_campo = ?", nome));
    }

    private static AssociacaoEstrutural estrutural(String campo, int ordem) {
        return new AssociacaoEstrutural(campo(campo), new Ordem(ordem), true, null, null);
    }

    private static AssociacaoVariavel variavel(String campo, int ordem) {
        return new AssociacaoVariavel(campo(campo), new Ordem(ordem), true, null);
    }

    /**
     * Roda T1 numa thread até a pausa (já leu), roda T2 inteira nesta thread (confirma) e libera T1. Devolve a falha
     * de T1 (o teste exige que exista).
     */
    private static Throwable t1PerdeParaT2(Consumer<Runnable> primeira, Runnable segunda) throws Exception {
        var leu = new CountDownLatch(1);
        var liberar = new CountDownLatch(1);
        var executor = Executors.newSingleThreadExecutor();
        try {
            var t1 = executor.submit(() -> primeira.accept(() -> {
                leu.countDown();
                aguardar(liberar);
            }));
            assertTrue(leu.await(10, TimeUnit.SECONDS), "T1 não chegou à pausa");
            segunda.run();
            liberar.countDown();
            return assertThrows(ExecutionException.class, () -> t1.get(15, TimeUnit.SECONDS)).getCause();
        } finally {
            liberar.countDown();
            executor.shutdownNow();
        }
    }

    private IdTemplate novoEstrutural(String nome) {
        return transacao.executar(() -> estruturais.criar(new NovoTemplate(new Nome(nome), null))).idTemplate();
    }

    private IdTemplate novoVariavel(String nome) {
        return transacao.executar(() -> variaveis.criar(new NovoTemplate(new Nome(nome), null))).idTemplate();
    }

    private void substituirEstrutural(IdTemplate id, List<AssociacaoEstrutural> lista, Runnable pausa) {
        transacao.executar(() -> {
            TemplateEstrutural lido = estruturais.buscar(id).orElseThrow();
            pausa.run();
            return estruturais.substituirCampos(lido.substituirCampos(lista, AGORA));
        });
    }

    private void substituirVariavel(IdTemplate id, List<AssociacaoVariavel> lista, Runnable pausa) {
        transacao.executar(() -> {
            TemplateVariavel lido = variaveis.buscar(id).orElseThrow();
            pausa.run();
            return variaveis.substituirCampos(lido.substituirCampos(lista, AGORA));
        });
    }

    private static long versaoEstrutural(IdTemplate id) {
        return Admin.numero("SELECT data_version FROM catalogo.template_estrutural WHERE id_template_estrutural = ?",
                id.valor());
    }

    private static long versaoVariavel(IdTemplate id) {
        return Admin.numero("SELECT data_version FROM catalogo.template_variavel WHERE id_template_variavel = ?",
                id.valor());
    }

    private static List<Object> camposEstrutural(IdTemplate id) {
        return Admin.coluna("SELECT id_campo FROM catalogo.template_estrutural_campo WHERE id_template_estrutural = ? "
                + "ORDER BY ordem", id.valor());
    }

    private static List<Object> camposVariavel(IdTemplate id) {
        return Admin.coluna("SELECT id_campo FROM catalogo.template_variavel_campo WHERE id_template_variavel = ? "
                + "ORDER BY ordem", id.valor());
    }

    @Test
    @Timeout(60)
    @DisplayName("PATCH de template estrutural: T1 perde com 412 e o nome de T2 permanece")
    void patchTemplate() throws Exception {
        IdTemplate id = novoEstrutural("Corrida PATCH");
        Throwable falha = t1PerdeParaT2(pausa -> transacao.executar(() -> {
            TemplateEstrutural lido = estruturais.buscar(id).orElseThrow();
            pausa.run();
            return estruturais.alterar(lido.alterar(new AlteracaoTemplate(Alteracao.define(new Nome("T1")),
                    Alteracao.mantem()), AGORA));
        }), () -> transacao.executar(() -> estruturais.alterar(estruturais.buscar(id).orElseThrow().alterar(
                new AlteracaoTemplate(Alteracao.define(new Nome("T2")), Alteracao.mantem()), AGORA))));

        assertInstanceOf(VersaoDesatualizadaException.class, falha);
        assertEquals("T2", Admin.valor("SELECT nome_template FROM catalogo.template_estrutural "
                + "WHERE id_template_estrutural = ?", id.valor()));
        assertEquals(1L, versaoEstrutural(id));
    }

    @Test
    @Timeout(60)
    @DisplayName("PUT de campos do estrutural sem colisão: T1 perde com 412; fica a lista de T2")
    void putEstruturalSemColisao() throws Exception {
        IdTemplate id = novoEstrutural("Corrida PUT sem colisão");
        Throwable falha = t1PerdeParaT2(
                pausa -> substituirEstrutural(id, List.of(estrutural("valor", 1)), pausa),
                () -> substituirEstrutural(id, List.of(estrutural("id_transacao", 1)), () -> { }));

        assertInstanceOf(VersaoDesatualizadaException.class, falha);
        assertEquals(List.of(campo("id_transacao").valor()), camposEstrutural(id));
        assertEquals(1L, versaoEstrutural(id));
    }

    @Test
    @Timeout(60)
    @DisplayName("PUT de campos do estrutural com os dois incluindo o mesmo campo: T1 perde com 412, não 409")
    void putEstruturalMesmoCampo() throws Exception {
        IdTemplate id = novoEstrutural("Corrida PUT mesmo campo");
        Throwable falha = t1PerdeParaT2(
                pausa -> substituirEstrutural(id, List.of(estrutural("valor", 1)), pausa),
                () -> substituirEstrutural(id, List.of(estrutural("valor", 2)), () -> { }));

        assertInstanceOf(VersaoDesatualizadaException.class, falha);
        assertEquals(2L, Admin.numero("SELECT ordem FROM catalogo.template_estrutural_campo "
                + "WHERE id_template_estrutural = ?", id.valor()));
        assertEquals(1L, versaoEstrutural(id));
    }

    @Test
    @Timeout(60)
    @DisplayName("PUT de campos do variável sem colisão: T1 perde com 412; fica a lista de T2")
    void putVariavelSemColisao() throws Exception {
        IdTemplate id = novoVariavel("Corrida PUT variável sem colisão");
        Throwable falha = t1PerdeParaT2(
                pausa -> substituirVariavel(id, List.of(variavel("valor", 1)), pausa),
                () -> substituirVariavel(id, List.of(variavel("id_transacao", 1)), () -> { }));

        assertInstanceOf(VersaoDesatualizadaException.class, falha);
        assertEquals(List.of(campo("id_transacao").valor()), camposVariavel(id));
        assertEquals(1L, versaoVariavel(id));
    }

    @Test
    @Timeout(60)
    @DisplayName("PUT de campos do variável com os dois incluindo o mesmo campo: T1 perde com 412, não 409")
    void putVariavelMesmoCampo() throws Exception {
        IdTemplate id = novoVariavel("Corrida PUT variável mesmo campo");
        Throwable falha = t1PerdeParaT2(
                pausa -> substituirVariavel(id, List.of(variavel("valor", 1)), pausa),
                () -> substituirVariavel(id, List.of(variavel("valor", 2)), () -> { }));

        assertInstanceOf(VersaoDesatualizadaException.class, falha);
        assertEquals(2L, Admin.numero("SELECT ordem FROM catalogo.template_variavel_campo "
                + "WHERE id_template_variavel = ?", id.valor()));
        assertEquals(1L, versaoVariavel(id));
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
}
