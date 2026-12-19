package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.BancoDeTeste;
import br.com.srportto.gestaocomprovantescommand.ClienteApi;
import br.com.srportto.gestaocomprovantescommand.infrastructure.persistence.Admin;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Publicação de rascunho (design D3, requisito "Publicar modelo"), ponta a ponta pela API. Cada teste limpa o que
 * criou no {@code finally}: modelo ATIVO é apagado com os triggers desligados só na conexão de limpeza
 * ({@link Admin#apagarIgnorandoTriggers}); o seed (COMPPIX v1/v2/v3, COMPBOL v1/v2, COMPTED v1) não é publicado.
 */
class PublicacaoModeloApiTest extends ApiTest {

    private static String caminho(String idModelo, int versao) {
        return "/modelos/" + idModelo + "/versoes/" + versao + "/publicacao";
    }

    private ClienteApi.Resposta publicar(String idModelo, int versao, String ifMatch) {
        return api.post(caminho(idModelo, versao), null,
                Map.of("Idempotency-Key", UUID.randomUUID().toString(), "If-Match", ifMatch));
    }

    private ClienteApi.Resposta clonarCompPixV2() {
        return api.post("/modelos/COMPPIX/versoes/2/clones", null, comChave());
    }

    private static String situacaoModelo(String idModelo, int versao) {
        return Admin.valor("SELECT situacao FROM catalogo.modelo WHERE id_modelo = ? AND versao = ?", idModelo, versao)
                .toString();
    }

    private static String situacaoEstrutural(String id) {
        return Admin.valor("SELECT situacao FROM catalogo.template_estrutural WHERE id_template_estrutural = "
                + "CAST(? AS uuid)", id).toString();
    }

    private static String situacaoVariavel(String id) {
        return Admin.valor("SELECT situacao FROM catalogo.template_variavel WHERE id_template_variavel = "
                + "CAST(? AS uuid)", id).toString();
    }

    private static long dataVersionEstrutural(String id) {
        return Admin.numero("SELECT data_version FROM catalogo.template_estrutural WHERE id_template_estrutural = "
                + "CAST(? AS uuid)", id);
    }

    private static long dataVersionVariavel(String id) {
        return Admin.numero("SELECT data_version FROM catalogo.template_variavel WHERE id_template_variavel = "
                + "CAST(? AS uuid)", id);
    }

    /** idModelo novo e válido ({@code ^[A-Z0-9_]{1,10}$}), único por teste. */
    private static String idModeloNovo(String prefixo) {
        return prefixo + UUID.randomUUID().toString().replace("-", "").substring(0, 5).toUpperCase(Locale.ROOT);
    }

    /**
     * Apaga o modelo (e, se pedido, os templates dele) com os triggers desligados na conexão de limpeza. Só usar com
     * templates criados pelo próprio teste: os do seed são compartilhados.
     */
    static void apagarModeloPublicado(String idModelo, int versao, boolean apagarTemplates) {
        Object estrutural = Admin.valor("SELECT id_template_estrutural::text FROM catalogo.modelo "
                + "WHERE id_modelo = ? AND versao = ?", idModelo, versao);
        Object variavel = Admin.valor("SELECT id_template_variavel::text FROM catalogo.modelo "
                + "WHERE id_modelo = ? AND versao = ?", idModelo, versao);
        var sqls = new java.util.ArrayList<String>();
        sqls.add("DELETE FROM catalogo.modelo WHERE id_modelo = '" + idModelo + "' AND versao = " + versao);
        if (apagarTemplates && estrutural != null) {
            sqls.add("DELETE FROM catalogo.template_estrutural_campo WHERE id_template_estrutural = '"
                    + estrutural + "'");
            sqls.add("DELETE FROM catalogo.template_estrutural WHERE id_template_estrutural = '" + estrutural + "'");
        }
        if (apagarTemplates && variavel != null) {
            sqls.add("DELETE FROM catalogo.template_variavel_campo WHERE id_template_variavel = '" + variavel + "'");
            sqls.add("DELETE FROM catalogo.template_variavel WHERE id_template_variavel = '" + variavel + "'");
        }
        Admin.apagarIgnorandoTriggers(sqls.toArray(String[]::new));
    }

    @Test
    @DisplayName("Publicar com outra versão ativa (COMPPIX v4 com v2 ATIVO): 200, v2 e v4 ATIVO, templates do v4 PUBLICADO")
    void publicarComOutraVersaoAtiva() {
        var clone = clonarCompPixV2().status(201);
        String etagRascunho = clone.etag();
        String te = clone.json().get("idTemplateEstrutural").asString();
        String tv = clone.json().get("idTemplateVariavel").asString();
        try {
            var publicado = publicar("COMPPIX", 4, etagRascunho).status(200).cumpreContrato("Modelo");
            assertEquals("ATIVO", publicado.json().get("situacao").asString());
            assertEquals(4, publicado.json().get("versao").asInt());
            assertNotEquals(etagRascunho, publicado.etag());
            assertEquals(publicado.etag(), api.get("/modelos/COMPPIX/versoes/4").status(200).etag());
            assertEquals("ATIVO", situacaoModelo("COMPPIX", 2));
            assertEquals("ATIVO", situacaoModelo("COMPPIX", 4));
            assertEquals("PUBLICADO", situacaoEstrutural(te));
            assertEquals("PUBLICADO", situacaoVariavel(tv));
        } finally {
            apagarModeloPublicado("COMPPIX", 4, true);
        }
    }

    @Test
    @DisplayName("COMPBOL v2 (seed, sem indexador 1): 422 com templateEstrutural.posicaoIndexador e nada muda")
    void publicarSemIndexadorUm() {
        String te = templateEstruturalDe("COMPBOL", 2);
        String tv = templateVariavelDe("COMPBOL", 2);
        String etagModelo = api.get("/modelos/COMPBOL/versoes/2").status(200).etag();
        String etagTe = etagEstrutural(te);
        long versaoTe = dataVersionEstrutural(te);

        var resposta = publicar("COMPBOL", 2, etagModelo).status(422);

        assertEquals(List.of("templateEstrutural.posicaoIndexador"), resposta.parametros());
        resposta.semDetalhesInternos();
        assertEquals("RASCUNHO", situacaoModelo("COMPBOL", 2));
        assertEquals("RASCUNHO", situacaoEstrutural(te));
        assertEquals("RASCUNHO", situacaoVariavel(tv));
        assertEquals(versaoTe, dataVersionEstrutural(te));
        assertEquals(etagModelo, api.get("/modelos/COMPBOL/versoes/2").status(200).etag());
        assertEquals(etagTe, etagEstrutural(te));
    }

    @Test
    @DisplayName("Rascunho sem templates: 422 com idTemplateEstrutural e idTemplateVariavel")
    void publicarSemTemplates() {
        String id = idModeloNovo("PUBV");
        String etag = api.post("/modelos", "{\"idModelo\":\"" + id + "\",\"descricao\":\"Sem templates\"}", comChave())
                .status(201).etag();
        try {
            var resposta = publicar(id, 1, etag).status(422);
            assertEquals(2, resposta.parametros().size());
            assertTrue(resposta.parametros().containsAll(List.of("idTemplateEstrutural", "idTemplateVariavel")),
                    resposta.corpo());
            assertEquals("RASCUNHO", situacaoModelo(id, 1));
        } finally {
            ClonagemModeloApiTest.apagarModelo(id, 1);
        }
    }

    @Test
    @DisplayName("Publicar modelo já ATIVO (COMPPIX v2, com o ETag dele): 409")
    void publicarJaPublicado() {
        String etag = api.get("/modelos/COMPPIX/versoes/2").status(200).etag();
        String te = templateEstruturalDe("COMPPIX", 2);

        publicar("COMPPIX", 2, etag).status(409);

        assertEquals("ATIVO", situacaoModelo("COMPPIX", 2));
        assertEquals("PUBLICADO", situacaoEstrutural(te));
    }

    @Test
    @DisplayName("Template compartilhado já PUBLICADO (rascunho apontando aos templates do COMPPIX v2): 200, ETag dos templates inalterado")
    void templateCompartilhadoJaPublicado() {
        String te = templateEstruturalDe("COMPPIX", 2);
        String tv = templateVariavelDe("COMPPIX", 2);
        String etagTe = etagEstrutural(te);
        String etagTv = api.get("/templates-variaveis/" + tv).status(200).etag();
        long versaoTe = dataVersionEstrutural(te);
        long versaoTv = dataVersionVariavel(tv);
        String id = idModeloNovo("PUBC");
        String etag = api.post("/modelos", "{\"idModelo\":\"" + id + "\",\"descricao\":\"Compartilha templates\","
                + "\"idTemplateEstrutural\":\"" + te + "\",\"idTemplateVariavel\":\"" + tv + "\"}", comChave())
                .status(201).etag();
        try {
            publicar(id, 1, etag).status(200);

            assertEquals("ATIVO", situacaoModelo(id, 1));
            assertEquals(etagTe, etagEstrutural(te));
            assertEquals(etagTv, api.get("/templates-variaveis/" + tv).status(200).etag());
            assertEquals(versaoTe, dataVersionEstrutural(te));
            assertEquals(versaoTv, dataVersionVariavel(tv));
            assertEquals("PUBLICADO", situacaoEstrutural(te));
        } finally {
            // só o modelo: os templates são do seed e continuam referenciados pelo COMPPIX v2
            apagarModeloPublicado(id, 1, false);
        }
    }

    @Test
    @DisplayName("Sem If-Match: 428; ETag velho: 412; nada muda")
    void semIfMatchEEtagVelho() {
        var clone = clonarCompPixV2().status(201);
        String etagVelho = clone.etag();
        try {
            api.post(caminho("COMPPIX", 4), null, Map.of("Idempotency-Key", UUID.randomUUID().toString()))
                    .status(428);
            assertEquals("RASCUNHO", situacaoModelo("COMPPIX", 4));

            api.patch("/modelos/COMPPIX/versoes/4", "{\"descricao\":\"Nova descrição\"}", ifMatch(etagVelho))
                    .status(200);
            publicar("COMPPIX", 4, etagVelho).status(412);
            assertEquals("RASCUNHO", situacaoModelo("COMPPIX", 4));
        } finally {
            ClonagemModeloApiTest.apagarModelo("COMPPIX", 4);
        }
    }

    @Test
    @DisplayName("Retry com a mesma Idempotency-Key e o mesmo If-Match: 200 igual ao primeiro; outro If-Match: 422 da idempotência")
    void retryAposSucesso() {
        var clone = clonarCompPixV2().status(201);
        String etagRascunho = clone.etag();
        String chave = UUID.randomUUID().toString();
        Map<String, String> cabecalhos = Map.of("Idempotency-Key", chave, "If-Match", etagRascunho);
        try {
            var primeiro = api.post(caminho("COMPPIX", 4), null, cabecalhos).status(200);
            // o ETag do rascunho já está velho e o modelo já é ATIVO: só o replay explica o 200
            var retry = api.post(caminho("COMPPIX", 4), null, cabecalhos).status(200);

            assertEquals(primeiro.corpo(), retry.corpo());
            assertEquals(primeiro.etag(), retry.etag());
            assertEquals("ATIVO", situacaoModelo("COMPPIX", 4));

            api.post(caminho("COMPPIX", 4), null, Map.of("Idempotency-Key", chave, "If-Match", "\"999\""))
                    .status(422);
        } finally {
            apagarModeloPublicado("COMPPIX", 4, true);
        }
    }

    @Test
    @DisplayName("Lock de linha do modelo retido por outra sessão além do lock_timeout: 503 com Retry-After; depois, 200")
    void publicarComLockDeLinhaRetido() throws Exception {
        var clone = clonarCompPixV2().status(201);
        String etag = clone.etag();
        try {
            try (var conexao = BancoDeTeste.conexaoAdmin()) {
                conexao.setAutoCommit(false);
                try (var trava = conexao.prepareStatement("SELECT 1 FROM catalogo.modelo "
                        + "WHERE id_modelo = 'COMPPIX' AND versao = 4 FOR UPDATE")) {
                    trava.executeQuery().close();
                }
                long inicio = System.nanoTime();
                var resposta = publicar("COMPPIX", 4, etag).status(503).cumpreContrato("ProblemDetails")
                        .semDetalhesInternos();
                long ms = (System.nanoTime() - inicio) / 1_000_000L;
                assertTrue(resposta.cabecalho("Retry-After").matches("[1-9][0-9]*"), resposta.cabecalho("Retry-After"));
                assertTrue(ms >= 1_900 && ms < 4_000, "fora da janela do lock_timeout (2000 ms): " + ms + " ms");
                assertEquals("RASCUNHO", situacaoModelo("COMPPIX", 4));
                conexao.rollback();
            }
            // a trava saiu com o rollback: a mesma publicação (mesmo ETag, nada mudou) passa
            publicar("COMPPIX", 4, etag).status(200).cumpreContrato("Modelo");
            assertEquals("ATIVO", situacaoModelo("COMPPIX", 4));
        } finally {
            apagarModeloPublicado("COMPPIX", 4, true);
        }
    }

    /**
     * Prova do passo 2 (travar o template antes de ler): a publicação fica bloqueada enquanto outra sessão edita o
     * estrutural (tira o indexador 1) e só então lê o estado. Com o lock, lê o estado já editado e responde 422. Sem
     * o lock, leria o estado antigo, validaria e falharia depois (409 do trigger ou outro status), nunca 422.
     */
    @Test
    @DisplayName("Passo 2 trava o estrutural: a publicação espera a edição concorrente e responde 422 pelo estado editado")
    void passo2LeOEstadoAposEdicaoConcorrente() throws Exception {
        var clone = clonarCompPixV2().status(201);
        String etag = clone.etag();
        String te = clone.json().get("idTemplateEstrutural").asString();
        ExecutorService threads = Executors.newSingleThreadExecutor();
        try {
            try (var conexao = BancoDeTeste.conexaoAdmin()) {
                conexao.setAutoCommit(false);
                try (var trava = conexao.prepareStatement("SELECT 1 FROM catalogo.template_estrutural "
                        + "WHERE id_template_estrutural = CAST(? AS uuid) FOR UPDATE")) {
                    trava.setString(1, te);
                    trava.executeQuery().close();
                }
                try (var edicao = conexao.prepareStatement("UPDATE catalogo.template_estrutural_campo "
                        + "SET posicao_indexador = NULL WHERE id_template_estrutural = CAST(? AS uuid) "
                        + "AND posicao_indexador = 1")) {
                    edicao.setString(1, te);
                    assertEquals(1, edicao.executeUpdate());
                }
                try (var versao = conexao.prepareStatement("UPDATE catalogo.template_estrutural "
                        + "SET data_version = data_version + 1 WHERE id_template_estrutural = CAST(? AS uuid)")) {
                    versao.setString(1, te);
                    versao.executeUpdate();
                }
                var futuro = threads.submit(() -> publicar("COMPPIX", 4, etag));
                // espera a publicação ficar bloqueada num lock (no código atual, no FOR UPDATE do passo 2)
                long inicio = System.nanoTime();
                while (Admin.numero("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock' "
                        + "AND datname = current_database() AND query ILIKE '%template_estrutural%'") == 0) {
                    assertTrue(System.nanoTime() - inicio < 5_000_000_000L, "publicação não bloqueou");
                    Thread.sleep(20);
                }
                conexao.commit();
                var resposta = futuro.get(10, TimeUnit.SECONDS);
                assertEquals(422, resposta.status(), resposta.corpo());
                assertEquals(List.of("templateEstrutural.posicaoIndexador"), resposta.parametros());
                assertEquals("RASCUNHO", situacaoModelo("COMPPIX", 4));
            }
        } finally {
            threads.shutdownNow();
            apagarModeloPublicado("COMPPIX", 4, true);
        }
    }

    /**
     * Lock de linha do template (estrutural ou variável) retido por outra sessão: a publicação espera o lock_timeout
     * (2 s) e responde 503, sem mudar nada (modelo e templates seguem RASCUNHO); com o rollback da trava, a mesma
     * publicação passa. Determinístico: a trava é tomada antes da chamada.
     */
    @ParameterizedTest(name = "lock de {0} retido: 503, nada muda; depois do rollback, 200 ATIVO")
    @CsvSource({"template_estrutural, id_template_estrutural", "template_variavel, id_template_variavel"})
    void publicarComLockDoTemplateRetido(String tabela, String colunaId) throws Exception {
        var clone = clonarCompPixV2().status(201);
        String etag = clone.etag();
        String idTemplate = Admin.valor("SELECT " + colunaId + "::text FROM catalogo.modelo "
                + "WHERE id_modelo = 'COMPPIX' AND versao = 4").toString();
        try {
            try (var conexao = BancoDeTeste.conexaoAdmin()) {
                conexao.setAutoCommit(false);
                try (var trava = conexao.prepareStatement("SELECT 1 FROM catalogo." + tabela + " WHERE " + colunaId
                        + " = CAST(? AS uuid) FOR UPDATE")) {
                    trava.setString(1, idTemplate);
                    trava.executeQuery().close();
                }
                long inicio = System.nanoTime();
                var resposta = publicar("COMPPIX", 4, etag).status(503).cumpreContrato("ProblemDetails")
                        .semDetalhesInternos();
                long ms = (System.nanoTime() - inicio) / 1_000_000L;
                System.out.println("PublicacaoModeloApiTest lock de " + tabela + " retido: 503 em " + ms + " ms");
                assertTrue(resposta.cabecalho("Retry-After").matches("[1-9][0-9]*"), resposta.cabecalho("Retry-After"));
                assertTrue(ms >= 1_900 && ms < 4_000, "fora da janela do lock_timeout (2000 ms): " + ms + " ms");
                assertEquals("RASCUNHO", situacaoModelo("COMPPIX", 4));
                assertEquals("RASCUNHO", situacaoEstrutural(clone.json().get("idTemplateEstrutural").asString()));
                assertEquals("RASCUNHO", situacaoVariavel(clone.json().get("idTemplateVariavel").asString()));
                conexao.rollback();
            }
            publicar("COMPPIX", 4, etag).status(200).cumpreContrato("Modelo");
            assertEquals("ATIVO", situacaoModelo("COMPPIX", 4));
            assertEquals("PUBLICADO", situacaoEstrutural(clone.json().get("idTemplateEstrutural").asString()));
            assertEquals("PUBLICADO", situacaoVariavel(clone.json().get("idTemplateVariavel").asString()));
        } finally {
            apagarModeloPublicado("COMPPIX", 4, true);
        }
    }

    /** Campo novo pela API. O nome precisa ser único por teste: a unicidade do catálogo é (nome sem caixa, tipo). */
    private long criarCampo(String nome, String tipo) {
        return api.post("/campos", "{\"nomeCampo\":\"" + nome + "\",\"tipoDado\":\"" + tipo + "\"}", comChave())
                .status(201).json().get("idCampo").asLong();
    }

    /** Item da lista do PUT de template, com o idCampo já conhecido (o helper {@code item} busca pelo nome). */
    private static String itemCampo(long idCampo, int ordem, boolean aceitaNulo, Integer indexador) {
        return "{\"idCampo\":" + idCampo + ",\"ordem\":" + ordem + ",\"aceitaNuloVazio\":" + aceitaNulo
                + (indexador == null ? "" : ",\"posicaoIndexador\":" + indexador) + "}";
    }

    /** Substitui a lista de campos de um template pela API (If-Match com o ETag atual). */
    private void substituirCampos(String recurso, String idTemplate, String... itens) {
        String etag = api.get(recurso + "/" + idTemplate).status(200).etag();
        api.put(recurso + "/" + idTemplate + "/campos", "{\"campos\":[" + String.join(",", itens) + "]}",
                ifMatch(etag)).status(200);
    }

    /** Remove modelo, templates e campos criados pelo teste, com os triggers desligados só na conexão de limpeza. */
    private static void apagarTudo(String idModelo, String te, String tv, long... campos) {
        var sqls = new java.util.ArrayList<String>();
        sqls.add("DELETE FROM catalogo.modelo WHERE id_modelo = '" + idModelo + "'");
        sqls.add("DELETE FROM catalogo.template_estrutural_campo WHERE id_template_estrutural = '" + te + "'");
        sqls.add("DELETE FROM catalogo.template_estrutural WHERE id_template_estrutural = '" + te + "'");
        sqls.add("DELETE FROM catalogo.template_variavel_campo WHERE id_template_variavel = '" + tv + "'");
        sqls.add("DELETE FROM catalogo.template_variavel WHERE id_template_variavel = '" + tv + "'");
        for (long campo : campos) {
            sqls.add("DELETE FROM catalogo.campo WHERE id_campo = " + campo);
        }
        Admin.apagarIgnorandoTriggers(sqls.toArray(String[]::new));
    }

    @Test
    @DisplayName("Campos diferentes com o mesmo nome (cod TEXTO e Cod INTEIRO): 422 em templates.nomeCampo, nada muda")
    void nomeAmbiguoNaoPublica() {
        String sufixo = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String nome = "cod" + sufixo;
        long campoTexto = criarCampo(nome, "TEXTO");
        long campoInteiro = criarCampo("Cod" + sufixo, "INTEIRO");
        String te = criarEstrutural("Estrutura ambígua " + sufixo);
        String tv = criarVariavel("Variável ambígua " + sufixo);
        String id = idModeloNovo("AMB");
        try {
            // indexador 1 presente: a única violação é a ambiguidade
            substituirCampos("/templates-estruturais", te, itemCampo(campoTexto, 1, false, 1));
            substituirCampos("/templates-variaveis", tv, itemCampo(campoInteiro, 1, true, null));
            String etag = api.post("/modelos", "{\"idModelo\":\"" + id + "\",\"descricao\":\"Ambíguo\","
                    + "\"idTemplateEstrutural\":\"" + te + "\",\"idTemplateVariavel\":\"" + tv + "\"}", comChave())
                    .status(201).etag();

            var resposta = publicar(id, 1, etag).status(422).cumpreContrato("ProblemDetails")
                    .semDetalhesInternos();

            assertEquals(List.of("templates.nomeCampo"), resposta.parametros());
            assertTrue(resposta.corpo().contains("campos diferentes com o mesmo nome: " + nome), resposta.corpo());
            assertEquals("RASCUNHO", situacaoModelo(id, 1));
            assertEquals("RASCUNHO", situacaoEstrutural(te));
            assertEquals("RASCUNHO", situacaoVariavel(tv));
        } finally {
            apagarTudo(id, te, tv, campoTexto, campoInteiro);
        }
    }

    @Test
    @DisplayName("Mesmo campo nos dois templates (estrutural com indexador 1 e variável): publicação aceita, 200")
    void mesmoCampoNosDoisTemplatesPublica() {
        String sufixo = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        long campo = criarCampo("mesmo" + sufixo, "TEXTO");
        String te = criarEstrutural("Estrutura compartilhada " + sufixo);
        String tv = criarVariavel("Variável compartilhada " + sufixo);
        String id = idModeloNovo("MSC");
        try {
            substituirCampos("/templates-estruturais", te, itemCampo(campo, 1, false, 1));
            substituirCampos("/templates-variaveis", tv, itemCampo(campo, 1, true, null));
            String etag = api.post("/modelos", "{\"idModelo\":\"" + id + "\",\"descricao\":\"Mesmo campo\","
                    + "\"idTemplateEstrutural\":\"" + te + "\",\"idTemplateVariavel\":\"" + tv + "\"}", comChave())
                    .status(201).etag();

            publicar(id, 1, etag).status(200).cumpreContrato("Modelo");

            assertEquals("ATIVO", situacaoModelo(id, 1));
        } finally {
            apagarTudo(id, te, tv, campo);
        }
    }
}
