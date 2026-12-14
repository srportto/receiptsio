package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.BancoDeTeste;
import br.com.srportto.gestaocomprovantescommand.ClienteApi;
import br.com.srportto.gestaocomprovantescommand.infrastructure.persistence.Admin;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Requirement "Clonar modelo como nova versão" (design D4), ponta a ponta: a rota com path, a idempotência, a cópia
 * dos templates e o retorno pelo contrato. Cada teste limpa o que criou no {@code finally}.
 */
class ClonagemModeloApiTest extends ApiTest {

    private static final String CAMINHO_CLONE_COMPPIX_V2 = "/modelos/COMPPIX/versoes/2/clones";

    /** Espera a largada comum das threads do teste de concorrência (limite de 10 s). */
    private static void aguardar(CountDownLatch largada) {
        try {
            largada.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Clone pela API; corpo nulo = requisição sem corpo (JSON declarado, corpo ausente). */
    private ClienteApi.Resposta clonar(String idModelo, int versao, String descricao) {
        String corpo = descricao == null ? null : "{\"descricao\":\"" + descricao + "\"}";
        return api.post("/modelos/" + idModelo + "/versoes/" + versao + "/clones", corpo, comChave());
    }

    /**
     * Apaga um modelo e os templates que ele referencia: o modelo antes (FK), depois as associações e a raiz de cada
     * template. Ids nulos e inexistentes são ignorados pelo DELETE.
     */
    static void apagarModelo(String idModelo, int versao) {
        Object estrutural = Admin.valor("SELECT id_template_estrutural::text FROM catalogo.modelo "
                + "WHERE id_modelo = ? AND versao = ?", idModelo, versao);
        Object variavel = Admin.valor("SELECT id_template_variavel::text FROM catalogo.modelo "
                + "WHERE id_modelo = ? AND versao = ?", idModelo, versao);
        Admin.executar("DELETE FROM catalogo.modelo WHERE id_modelo = ? AND versao = ?", idModelo, versao);
        apagarTemplateEstrutural(estrutural == null ? null : estrutural.toString());
        apagarTemplateVariavel(variavel == null ? null : variavel.toString());
    }

    static void apagarTemplateEstrutural(String id) {
        Admin.executar("DELETE FROM catalogo.template_estrutural_campo WHERE id_template_estrutural = CAST(? AS uuid)",
                id);
        Admin.executar("DELETE FROM catalogo.template_estrutural WHERE id_template_estrutural = CAST(? AS uuid)", id);
    }

    static void apagarTemplateVariavel(String id) {
        Admin.executar("DELETE FROM catalogo.template_variavel_campo WHERE id_template_variavel = CAST(? AS uuid)", id);
        Admin.executar("DELETE FROM catalogo.template_variavel WHERE id_template_variavel = CAST(? AS uuid)", id);
    }

    /** Associações do template estrutural, ordenadas por campo (consulta direta, sem passar pela aplicação). */
    static List<Object> associacoesEstruturais(String id) {
        return Admin.coluna("SELECT concat_ws('|', id_campo, ordem, aceita_nulo_vazio, "
                + "coalesce(posicao_indexador::text, '-'), coalesce(descricao_campo_template, '-')) "
                + "FROM catalogo.template_estrutural_campo WHERE id_template_estrutural = CAST(? AS uuid) "
                + "ORDER BY id_campo", id);
    }

    static List<Object> associacoesVariaveis(String id) {
        return Admin.coluna("SELECT concat_ws('|', id_campo, ordem, aceita_nulo_vazio, "
                + "coalesce(descricao_campo_template, '-')) "
                + "FROM catalogo.template_variavel_campo WHERE id_template_variavel = CAST(? AS uuid) "
                + "ORDER BY id_campo", id);
    }

    private String etagVariavel(String id) {
        return api.get("/templates-variaveis/" + id).status(200).etag();
    }

    private static Object situacaoEstrutural(String id) {
        return Admin.valor("SELECT situacao FROM catalogo.template_estrutural WHERE id_template_estrutural = "
                + "CAST(? AS uuid)", id);
    }

    private static Object situacaoVariavel(String id) {
        return Admin.valor("SELECT situacao FROM catalogo.template_variavel WHERE id_template_variavel = "
                + "CAST(? AS uuid)", id);
    }

    @Test
    @DisplayName("Clonar versão ativa (COMPPIX v2): 201, v4 RASCUNHO, associações iguais, origem com o mesmo ETag")
    void clonarVersaoAtiva() {
        String teOrigem = templateEstruturalDe("COMPPIX", 2);
        String tvOrigem = templateVariavelDe("COMPPIX", 2);
        String etagEstruturalAntes = etagEstrutural(teOrigem);
        String etagVariavelAntes = etagVariavel(tvOrigem);
        try {
            var criado = api.post(CAMINHO_CLONE_COMPPIX_V2, null, comChave()).status(201)
                    .cumpreContrato("Modelo");
            assertEquals("/modelos/COMPPIX/versoes/4", criado.cabecalho("Location"));
            var json = criado.json();
            assertEquals(4, json.get("versao").asInt());
            assertEquals("RASCUNHO", json.get("situacao").asString());
            String teClone = json.get("idTemplateEstrutural").asString();
            String tvClone = json.get("idTemplateVariavel").asString();
            assertNotEquals(teOrigem, teClone);
            assertNotEquals(tvOrigem, tvClone);
            assertFalse(associacoesEstruturais(teOrigem).isEmpty());
            assertEquals(associacoesEstruturais(teOrigem), associacoesEstruturais(teClone));
            assertEquals(associacoesVariaveis(tvOrigem), associacoesVariaveis(tvClone));
            assertEquals("RASCUNHO", situacaoEstrutural(teClone));
            assertEquals("RASCUNHO", situacaoVariavel(tvClone));
            assertEquals(etagEstruturalAntes, etagEstrutural(teOrigem));
            assertEquals(etagVariavelAntes, etagVariavel(tvOrigem));
        } finally {
            apagarModelo("COMPPIX", 4);
        }
    }

    @Test
    @DisplayName("Templates copiados se chamam 'Estrutura PIX v2 (cópia v4)' e 'Variáveis PIX v2 (cópia v4)'")
    void nomeCopiado() {
        try {
            var json = clonar("COMPPIX", 2, null).status(201).json();
            String te = json.get("idTemplateEstrutural").asString();
            String tv = json.get("idTemplateVariavel").asString();
            assertEquals("Estrutura PIX v2 (cópia v4)", Admin.valor("SELECT nome_template FROM "
                    + "catalogo.template_estrutural WHERE id_template_estrutural = CAST(? AS uuid)", te));
            assertEquals("Variáveis PIX v2 (cópia v4)", Admin.valor("SELECT nome_template FROM "
                    + "catalogo.template_variavel WHERE id_template_variavel = CAST(? AS uuid)", tv));
            assertEquals("RASCUNHO", situacaoEstrutural(te));
            assertEquals("RASCUNHO", situacaoVariavel(tv));
        } finally {
            apagarModelo("COMPPIX", 4);
        }
    }

    @Test
    @DisplayName("Clonar rascunho sem template variável: clone com estrutural copiado e idTemplateVariavel nulo")
    void rascunhoSemVariavel() {
        String te = criarEstrutural("Estrutura CLONSEM");
        api.post("/modelos", "{\"idModelo\":\"CLONSEM\",\"descricao\":\"só estrutural\",\"idTemplateEstrutural\":\""
                + te + "\"}", comChave()).status(201);
        try {
            var json = clonar("CLONSEM", 1, null).status(201).cumpreContrato("Modelo").json();
            assertEquals(2, json.get("versao").asInt());
            assertTrue(json.get("idTemplateVariavel").isNull());
            String teClone = json.get("idTemplateEstrutural").asString();
            assertNotEquals(te, teClone);
            assertEquals(associacoesEstruturais(te), associacoesEstruturais(teClone));
        } finally {
            apagarModelo("CLONSEM", 2);
            apagarModelo("CLONSEM", 1);
            apagarTemplateEstrutural(te);
        }
    }

    @Test
    @DisplayName("Descrição informada no corpo: o modelo novo tem essa descrição")
    void descricaoInformada() {
        try {
            var json = clonar("COMPPIX", 2, "PIX v4 com QR").status(201).cumpreContrato("Modelo").json();
            assertEquals("PIX v4 com QR", json.get("descricao").asString());
        } finally {
            apagarModelo("COMPPIX", 4);
        }
    }

    @Test
    @DisplayName("Editar a descrição depois do clone (PATCH com o ETag do clone): 200, novo ETag; origem intacta")
    void editarDescricaoDepoisDoClone() {
        String descricaoOrigem = Admin.valor("SELECT descricao FROM catalogo.modelo WHERE id_modelo = 'COMPPIX' "
                + "AND versao = 2").toString();
        try {
            var criado = clonar("COMPPIX", 2, null).status(201);
            var alterado = api.patch("/modelos/COMPPIX/versoes/4", "{\"descricao\":\"PIX v4 revisado\"}",
                    ifMatch(criado.etag())).status(200).cumpreContrato("Modelo");
            assertEquals("PIX v4 revisado", alterado.json().get("descricao").asString());
            assertNotEquals(criado.etag(), alterado.etag());
            assertEquals(descricaoOrigem, Admin.valor("SELECT descricao FROM catalogo.modelo WHERE id_modelo = "
                    + "'COMPPIX' AND versao = 2"));
        } finally {
            apagarModelo("COMPPIX", 4);
        }
    }

    @Test
    @DisplayName("Origem inexistente (COMPPIX v999): 404 e nada criado")
    void origemInexistente() {
        long modelosAntes = Admin.numero("SELECT count(*) FROM catalogo.modelo");
        long estruturaisAntes = Admin.numero("SELECT count(*) FROM catalogo.template_estrutural");
        long variaveisAntes = Admin.numero("SELECT count(*) FROM catalogo.template_variavel");
        clonar("COMPPIX", 999, null).status(404).cumpreContrato("ProblemDetails").semDetalhesInternos();
        assertEquals(modelosAntes, Admin.numero("SELECT count(*) FROM catalogo.modelo"));
        assertEquals(estruturaisAntes, Admin.numero("SELECT count(*) FROM catalogo.template_estrutural"));
        assertEquals(variaveisAntes, Admin.numero("SELECT count(*) FROM catalogo.template_variavel"));
    }

    @Test
    @DisplayName("Retry com a mesma chave e corpo: mesma resposta, uma só versão; chave com outro corpo: 422")
    void retryComMesmaChave() {
        var chave = comChave();
        try {
            var primeira = api.post(CAMINHO_CLONE_COMPPIX_V2, "{\"descricao\":\"PIX v4 com QR\"}", chave)
                    .status(201).cumpreContrato("Modelo");
            var repetida = api.post(CAMINHO_CLONE_COMPPIX_V2, "{\"descricao\":\"PIX v4 com QR\"}", chave)
                    .status(201).cumpreContrato("Modelo");
            assertEquals(primeira.corpo(), repetida.corpo());
            assertEquals(primeira.cabecalho("Location"), repetida.cabecalho("Location"));
            assertEquals(primeira.etag(), repetida.etag());
            assertEquals(4L, Admin.numero("SELECT count(*) FROM catalogo.modelo WHERE id_modelo = 'COMPPIX'"));
            assertEquals(1L, Admin.numero("SELECT count(*) FROM catalogo.template_estrutural WHERE nome_template = "
                    + "'Estrutura PIX v2 (cópia v4)'"));
            api.post(CAMINHO_CLONE_COMPPIX_V2, "{\"descricao\":\"outra\"}", chave).status(422)
                    .cumpreContrato("ProblemDetails");
            assertEquals(4L, Admin.numero("SELECT count(*) FROM catalogo.modelo WHERE id_modelo = 'COMPPIX'"));
        } finally {
            apagarModelo("COMPPIX", 4);
        }
    }

    @Test
    @DisplayName("Versões esgotadas (CLONMAX v999): 422 com errors em versao e nada criado")
    void versoesEsgotadas() {
        Admin.executar("INSERT INTO catalogo.modelo (id_modelo, versao, descricao, situacao) "
                + "VALUES ('CLONMAX', 999, 'teto de versões', 'RASCUNHO')");
        try {
            var resposta = clonar("CLONMAX", 999, null).status(422).cumpreContrato("ProblemDetails");
            assertEquals(List.of("versao"), resposta.parametros());
            assertEquals(1L, Admin.numero("SELECT count(*) FROM catalogo.modelo WHERE id_modelo = 'CLONMAX'"));
        } finally {
            apagarModelo("CLONMAX", 999);
        }
    }

    @Test
    @DisplayName("Chave de idempotência escopada pelo path: a mesma chave em outra origem é outra operação")
    void chaveEscopadaPeloPath() {
        var chave = comChave();
        try {
            assertEquals("/modelos/COMPPIX/versoes/4",
                    api.post(CAMINHO_CLONE_COMPPIX_V2, null, chave).status(201).cabecalho("Location"));
            // mesma chave, outra origem (COMPPIX v3): a rota com path é outra, então não é replay; cria a v5
            var outra = api.post("/modelos/COMPPIX/versoes/3/clones", null, chave).status(201)
                    .cumpreContrato("Modelo");
            assertEquals("/modelos/COMPPIX/versoes/5", outra.cabecalho("Location"));
            assertEquals(5L, Admin.numero("SELECT count(*) FROM catalogo.modelo WHERE id_modelo = 'COMPPIX'"));
        } finally {
            apagarModelo("COMPPIX", 5);
            apagarModelo("COMPPIX", 4);
        }
    }

    @Test
    @DisplayName("Sem Idempotency-Key: 400 apontando o header e nada criado")
    void semChave() {
        assertEquals(List.of("Idempotency-Key"), api.post(CAMINHO_CLONE_COMPPIX_V2, null, Map.of()).status(400)
                .cumpreContrato("ProblemDetails").parametros());
        assertEquals(3L, Admin.numero("SELECT count(*) FROM catalogo.modelo WHERE id_modelo = 'COMPPIX'"));
    }

    @Test
    @Timeout(120)
    @DisplayName("Dois clones simultâneos de COMPPIX v2 (chaves diferentes): as duas 201, versões 4 e 5, sem 409 nem 500")
    void clonesSimultaneos() throws Exception {
        var largada = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            CompletableFuture<ClienteApi.Resposta> primeira = CompletableFuture.supplyAsync(() -> {
                aguardar(largada);
                return api.post(CAMINHO_CLONE_COMPPIX_V2, null, comChave());
            }, threads);
            CompletableFuture<ClienteApi.Resposta> segunda = CompletableFuture.supplyAsync(() -> {
                aguardar(largada);
                return api.post(CAMINHO_CLONE_COMPPIX_V2, null, comChave());
            }, threads);
            largada.countDown();
            var a = primeira.get(60, TimeUnit.SECONDS);
            var b = segunda.get(60, TimeUnit.SECONDS);
            // as duas respostas vêm da thread principal, para que a asserção falhe com a resposta completa
            assertEquals(201, a.status(), a.corpo());
            assertEquals(201, b.status(), b.corpo());
            Set<String> locations = Set.of(a.cabecalho("Location"), b.cabecalho("Location"));
            System.out.println("ClonagemModeloApiTest clones simultâneos: Location=" + locations);
            assertEquals(Set.of("/modelos/COMPPIX/versoes/4", "/modelos/COMPPIX/versoes/5"), locations);
            assertEquals(5L, Admin.numero("SELECT count(*) FROM catalogo.modelo WHERE id_modelo = 'COMPPIX'"));
        } finally {
            threads.shutdownNow();
            apagarModelo("COMPPIX", 5);
            apagarModelo("COMPPIX", 4);
        }
    }

    @Test
    @DisplayName("Clone com o advisory lock do id_modelo retido por outra sessão: 503 com Retry-After, nada criado; depois do rollback, a mesma chave cria a v4")
    void cloneComLockDoIdModeloRetido() throws Exception {
        long modelosAntes = Admin.numero("SELECT count(*) FROM catalogo.modelo");
        long estruturaisAntes = Admin.numero("SELECT count(*) FROM catalogo.template_estrutural");
        long variaveisAntes = Admin.numero("SELECT count(*) FROM catalogo.template_variavel");
        var chave = comChave();
        try {
            try (var conexao = BancoDeTeste.conexaoAdmin()) {
                conexao.setAutoCommit(false);
                try (var trava = conexao.prepareStatement("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))")) {
                    trava.setString(1, "catalogo.modelo:COMPPIX");
                    trava.executeQuery().close();
                }
                long inicio = System.nanoTime();
                var resposta = api.post(CAMINHO_CLONE_COMPPIX_V2, null, chave).status(503)
                        .cumpreContrato("ProblemDetails").semDetalhesInternos();
                long ms = (System.nanoTime() - inicio) / 1_000_000L;
                System.out.println("ClonagemModeloApiTest lock retido: 503 em " + ms + " ms, Retry-After="
                        + resposta.cabecalho("Retry-After"));
                assertTrue(resposta.cabecalho("Retry-After").matches("[1-9][0-9]*"), resposta.cabecalho("Retry-After"));
                assertTrue(ms >= 1_900 && ms < 4_000, "fora da janela do lock_timeout (2000 ms): " + ms + " ms");
                assertEquals(modelosAntes, Admin.numero("SELECT count(*) FROM catalogo.modelo"));
                assertEquals(estruturaisAntes, Admin.numero("SELECT count(*) FROM catalogo.template_estrutural"));
                assertEquals(variaveisAntes, Admin.numero("SELECT count(*) FROM catalogo.template_variavel"));
                conexao.rollback();
            }
            // o 503 foi na mesma transação da reserva da chave: o rollback a desfaz, então a MESMA chave volta a criar
            var depois = api.post(CAMINHO_CLONE_COMPPIX_V2, null, chave).status(201).cumpreContrato("Modelo");
            assertEquals("/modelos/COMPPIX/versoes/4", depois.cabecalho("Location"));
        } finally {
            apagarModelo("COMPPIX", 4);
        }
    }

    @Test
    @DisplayName("Descrição vazia no corpo: 400 apontando descricao")
    void descricaoVazia() {
        assertEquals(List.of("descricao"), api.post(CAMINHO_CLONE_COMPPIX_V2, "{\"descricao\":\"  \"}", comChave())
                .status(400).cumpreContrato("ProblemDetails").parametros());
    }

    @Test
    @DisplayName("Descrição nula no corpo do clone: 400 apontando descricao, sem herdar a da origem, e nada criado")
    void descricaoNula() {
        long modelosAntes = contar("modelo");
        long estruturaisAntes = contar("template_estrutural");
        long variaveisAntes = contar("template_variavel");
        try {
            assertEquals(List.of("descricao"), api.post(CAMINHO_CLONE_COMPPIX_V2, "{\"descricao\":null}", comChave())
                    .status(400).cumpreContrato("ProblemDetails").parametros());
            assertEquals(modelosAntes, contar("modelo"));
            assertEquals(estruturaisAntes, contar("template_estrutural"));
            assertEquals(variaveisAntes, contar("template_variavel"));
        } finally {
            apagarModelo("COMPPIX", 4);
        }
    }

    @Test
    @DisplayName("Descrição nula com template inexistente: 400 apontando descricao (antes do 422), e nada criado")
    void descricaoNulaAntesDoTemplateInexistente() {
        long modelosAntes = contar("modelo");
        long estruturaisAntes = contar("template_estrutural");
        long variaveisAntes = contar("template_variavel");
        assertEquals(List.of("descricao"), api.post(CAMINHO_CLONE_COMPPIX_V2, "{\"descricao\":null,"
                + "\"idTemplateEstrutural\":\"" + UUID.randomUUID() + "\"}", comChave()).status(400)
                .cumpreContrato("ProblemDetails").parametros());
        assertEquals(modelosAntes, contar("modelo"));
        assertEquals(estruturaisAntes, contar("template_estrutural"));
        assertEquals(variaveisAntes, contar("template_variavel"));
    }

    @Test
    @DisplayName("Descrição ausente no corpo {}: 201 e o modelo novo herda a descrição da origem")
    void descricaoAusenteHerda() {
        String descricaoOrigem = Admin.valor("SELECT descricao FROM catalogo.modelo WHERE id_modelo = 'COMPPIX' "
                + "AND versao = 2").toString();
        try {
            var json = api.post(CAMINHO_CLONE_COMPPIX_V2, "{}", comChave()).status(201).cumpreContrato("Modelo").json();
            assertEquals(descricaoOrigem, json.get("descricao").asString());
        } finally {
            apagarModelo("COMPPIX", 4);
        }
    }

    // ---------------------------------------------------------------- templates informados no clone (design D2)

    private static long contar(String tabela) {
        return Admin.numero("SELECT count(*) FROM catalogo." + tabela);
    }

    /** Apaga o modelo e só as cópias de template que o teste criou: o template referenciado do seed nunca é tocado. */
    private static void apagarModeloECopias(String idModelo, int versao, String copiaEstrutural, String copiaVariavel) {
        Admin.executar("DELETE FROM catalogo.modelo WHERE id_modelo = ? AND versao = ?", idModelo, versao);
        apagarTemplateEstrutural(copiaEstrutural);
        apagarTemplateVariavel(copiaVariavel);
    }

    @Test
    @DisplayName("Clonar usando outro template variável: 201, estrutural copiado, variável referenciado e nada criado de variável")
    void clonarComVariavelInformado() {
        String tvInformado = templateVariavelDe("COMPTED", 1);
        String etagAntes = etagVariavel(tvInformado);
        long estruturaisAntes = contar("template_estrutural");
        long variaveisAntes = contar("template_variavel");
        String copiaEstrutural = null;
        try {
            var json = api.post(CAMINHO_CLONE_COMPPIX_V2, "{\"idTemplateVariavel\":\"" + tvInformado + "\"}", comChave())
                    .status(201).cumpreContrato("Modelo").json();
            copiaEstrutural = json.get("idTemplateEstrutural").asString();
            assertEquals(associacoesEstruturais(templateEstruturalDe("COMPPIX", 2)),
                    associacoesEstruturais(copiaEstrutural));
            assertEquals(tvInformado, json.get("idTemplateVariavel").asString());
            assertEquals("PUBLICADO", situacaoVariavel(tvInformado).toString());
            assertEquals(etagAntes, etagVariavel(tvInformado));
            assertEquals(estruturaisAntes + 1, contar("template_estrutural"));
            assertEquals(variaveisAntes, contar("template_variavel"));
        } finally {
            apagarModeloECopias("COMPPIX", 4, copiaEstrutural, null);
        }
    }

    @Test
    @DisplayName("Clonar informando os dois templates: 201 com os dois referenciados e nenhum template criado")
    void clonarComOsDoisInformados() {
        String te = templateEstruturalDe("COMPTED", 1);
        String tv = templateVariavelDe("COMPTED", 1);
        long estruturaisAntes = contar("template_estrutural");
        long variaveisAntes = contar("template_variavel");
        try {
            var json = api.post(CAMINHO_CLONE_COMPPIX_V2, "{\"idTemplateEstrutural\":\"" + te
                    + "\",\"idTemplateVariavel\":\"" + tv + "\"}", comChave()).status(201).cumpreContrato("Modelo")
                    .json();
            assertEquals(te, json.get("idTemplateEstrutural").asString());
            assertEquals(tv, json.get("idTemplateVariavel").asString());
            assertEquals(estruturaisAntes, contar("template_estrutural"));
            assertEquals(variaveisAntes, contar("template_variavel"));
        } finally {
            apagarModeloECopias("COMPPIX", 4, null, null);
        }
    }

    @Test
    @DisplayName("Completar template que a origem não tem: rascunho sem variável ganha o variável informado")
    void completarTemplateQueAOrigemNaoTem() {
        String te = criarEstrutural("Estrutura CLONTPL");
        api.post("/modelos", "{\"idModelo\":\"CLONTPL\",\"descricao\":\"só estrutural\",\"idTemplateEstrutural\":\""
                + te + "\"}", comChave()).status(201);
        String tv = templateVariavelDe("COMPTED", 1);
        long variaveisAntes = contar("template_variavel");
        String copiaEstrutural = null;
        try {
            var json = api.post("/modelos/CLONTPL/versoes/1/clones", "{\"idTemplateVariavel\":\"" + tv + "\"}",
                    comChave()).status(201).cumpreContrato("Modelo").json();
            copiaEstrutural = json.get("idTemplateEstrutural").asString();
            assertEquals(tv, json.get("idTemplateVariavel").asString());
            assertEquals(variaveisAntes, contar("template_variavel"));
        } finally {
            apagarModeloECopias("CLONTPL", 2, copiaEstrutural, null);
            apagarModelo("CLONTPL", 1);
        }
    }

    @Test
    @DisplayName("Template informado inexistente: 422 apontando a propriedade, e nenhum modelo nem template criado")
    void templateInformadoInexistente() {
        long modelosAntes = contar("modelo");
        long estruturaisAntes = contar("template_estrutural");
        long variaveisAntes = contar("template_variavel");
        var resposta = api.post(CAMINHO_CLONE_COMPPIX_V2, "{\"idTemplateEstrutural\":\"" + UUID.randomUUID() + "\"}",
                comChave()).status(422).cumpreContrato("ProblemDetails");
        assertEquals(List.of("idTemplateEstrutural"), resposta.parametros());
        assertEquals(modelosAntes, contar("modelo"));
        assertEquals(estruturaisAntes, contar("template_estrutural"));
        assertEquals(variaveisAntes, contar("template_variavel"));
    }

    @Test
    @DisplayName("Origem inexistente tem precedência sobre template informado inexistente: 404, sem 422")
    void origemInexistenteAntesDoTemplate() {
        long modelosAntes = contar("modelo");
        api.post("/modelos/COMPPIX/versoes/999/clones", "{\"idTemplateVariavel\":\"" + UUID.randomUUID() + "\"}",
                comChave()).status(404).cumpreContrato("ProblemDetails").semDetalhesInternos();
        assertEquals(modelosAntes, contar("modelo"));
    }

    @Test
    @DisplayName("Template informado como nulo: 400 apontando a propriedade (estrutural e variável), e nada criado")
    void templateInformadoNulo() {
        long modelosAntes = contar("modelo");
        long estruturaisAntes = contar("template_estrutural");
        long variaveisAntes = contar("template_variavel");
        assertEquals(List.of("idTemplateVariavel"), api.post(CAMINHO_CLONE_COMPPIX_V2,
                "{\"idTemplateVariavel\":null}", comChave()).status(400).cumpreContrato("ProblemDetails").parametros());
        assertEquals(List.of("idTemplateEstrutural"), api.post(CAMINHO_CLONE_COMPPIX_V2,
                "{\"idTemplateEstrutural\":null}", comChave()).status(400).cumpreContrato("ProblemDetails")
                .parametros());
        assertEquals(modelosAntes, contar("modelo"));
        assertEquals(estruturaisAntes, contar("template_estrutural"));
        assertEquals(variaveisAntes, contar("template_variavel"));
    }

    @Test
    @DisplayName("Mesma chave com outro template: 422 e nada criado")
    void mesmaChaveComOutroTemplate() {
        var chave = comChave();
        String copiaEstrutural = null;
        String outro = null;
        try {
            var primeira = api.post(CAMINHO_CLONE_COMPPIX_V2, "{\"idTemplateVariavel\":\""
                    + templateVariavelDe("COMPTED", 1) + "\"}", chave).status(201).cumpreContrato("Modelo").json();
            copiaEstrutural = primeira.get("idTemplateEstrutural").asString();
            outro = criarVariavel("Variáveis chave reutilizada");
            long modelosAntes = contar("modelo");
            long estruturaisAntes = contar("template_estrutural");
            long variaveisAntes = contar("template_variavel");
            api.post(CAMINHO_CLONE_COMPPIX_V2, "{\"idTemplateVariavel\":\"" + outro + "\"}", chave).status(422)
                    .cumpreContrato("ProblemDetails");
            assertEquals(modelosAntes, contar("modelo"));
            assertEquals(estruturaisAntes, contar("template_estrutural"));
            assertEquals(variaveisAntes, contar("template_variavel"));
        } finally {
            apagarModeloECopias("COMPPIX", 4, copiaEstrutural, null);
            apagarTemplateVariavel(outro);
        }
    }
}
