package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.BancoDeTeste;
import br.com.srportto.gestaocomprovantescommand.infrastructure.persistence.Admin;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Requirements "Criar modelo em rascunho", "Alterar modelo enquanto rascunho" e concorrência no modelo. */
class ModelosApiTest extends ApiTest {

    private ClienteApiResposta criarModelo(String idModelo, String te, String tv) {
        String corpo = "{\"idModelo\":\"" + idModelo + "\",\"descricao\":\"Modelo " + idModelo + "\""
                + (te == null ? "" : ",\"idTemplateEstrutural\":\"" + te + "\"")
                + (tv == null ? "" : ",\"idTemplateVariavel\":\"" + tv + "\"") + "}";
        return new ClienteApiResposta(api.post("/modelos", corpo, comChave()));
    }

    /** Atalho para não repetir o tipo aninhado do cliente. */
    private record ClienteApiResposta(br.com.srportto.gestaocomprovantescommand.ClienteApi.Resposta r) {
    }

    @Test
    @DisplayName("Modelo sem partes: 201, RASCUNHO, templates nulos, Location e ETag")
    void semPartes() {
        try {
            var resposta = criarModelo("COMPDOC", null, null).r().status(201).cumpreContrato("Modelo");
            assertEquals("/modelos/COMPDOC/versoes/1", resposta.cabecalho("Location"));
            assertEquals("\"0\"", resposta.etag());
            var json = resposta.json();
            assertEquals("RASCUNHO", json.get("situacao").asString());
            assertEquals(1, json.get("versao").asInt());
            assertTrue(json.get("idTemplateEstrutural").isNull() && json.get("idTemplateVariavel").isNull());
        } finally {
            Admin.executar("DELETE FROM catalogo.modelo WHERE id_modelo = 'COMPDOC'");
        }
    }

    @Test
    @DisplayName("Modelo com partes existentes: 201 com os dois templates referenciados")
    void comPartes() {
        String te = criarEstrutural("Estrutura MODPART");
        String tv = criarVariavel("Variáveis MODPART");
        var json = criarModelo("MODPART", te, tv).r().status(201).cumpreContrato("Modelo").json();
        assertEquals(te, json.get("idTemplateEstrutural").asString());
        assertEquals(tv, json.get("idTemplateVariavel").asString());
    }

    @Test
    @DisplayName("Reaproveitar o template publicado do COMPPIX v2: 201 e o template segue PUBLICADO e inalterado")
    void reaproveitarPublicado() {
        String te = templateEstruturalDe("COMPPIX", 2);
        String sql = "SELECT situacao || ':' || data_version || ':' || data_hora_atualizacao "
                + "FROM catalogo.template_estrutural WHERE id_template_estrutural = ?::uuid";
        Object antes = Admin.valor(sql, te);
        criarModelo("REUSO", te, null).r().status(201).cumpreContrato("Modelo");
        assertEquals(antes, Admin.valor(sql, te));
        assertTrue(antes.toString().startsWith("PUBLICADO:"));
    }

    @Test
    @DisplayName("idModelo já existente (COMPPIX): 409 com o detalhe do clone; nenhuma versão nova, nada muda")
    void idModeloExistente() {
        String sql = "SELECT descricao || data_version FROM catalogo.modelo WHERE id_modelo = 'COMPPIX' AND versao = 2";
        Object antes = Admin.valor(sql);
        var resposta = api.post("/modelos", "{\"idModelo\":\"COMPPIX\",\"descricao\":\"outra\"}", comChave())
                .status(409).cumpreContrato("ProblemDetails").semDetalhesInternos();
        assertTrue(resposta.json().get("detail").asString().contains("POST /modelos/COMPPIX/versoes/{versao}/clones"));
        assertEquals(antes, Admin.valor(sql));
        assertEquals(0L, Admin.numero("SELECT count(*) FROM catalogo.modelo WHERE id_modelo = 'COMPPIX' "
                + "AND descricao = 'outra'"));
    }

    @Test
    @DisplayName("Versão no corpo: 400 por propriedade desconhecida, nada gravado")
    void versaoNoCorpo() {
        var resposta = api.post("/modelos", "{\"idModelo\":\"MODVER\",\"versao\":2,\"descricao\":\"x\"}", comChave())
                .status(400).cumpreContrato("ProblemDetails");
        assertEquals(List.of("versao"), resposta.parametros());
        assertEquals(0L, Admin.numero("SELECT count(*) FROM catalogo.modelo WHERE id_modelo = 'MODVER'"));
    }

    @Test
    @DisplayName("Template inexistente: 422 identificando idTemplateEstrutural")
    void templateInexistente() {
        var resposta = criarModelo("MODINEX", UUID.randomUUID().toString(), null).r().status(422)
                .cumpreContrato("ProblemDetails");
        assertEquals(List.of("idTemplateEstrutural"), resposta.parametros());
    }

    @Test
    @DisplayName("Situação no corpo: 400 e nada gravado")
    void situacaoNoCorpo() {
        var resposta = api.post("/modelos", "{\"idModelo\":\"MODSIT\",\"descricao\":\"x\","
                + "\"situacao\":\"ATIVO\"}", comChave()).status(400).cumpreContrato("ProblemDetails");
        assertEquals(List.of("situacao"), resposta.parametros());
        assertEquals(0L, Admin.numero("SELECT count(*) FROM catalogo.modelo WHERE id_modelo = 'MODSIT'"));
    }

    @Test
    @DisplayName("idModelo \"comp pix\": 400 apontando idModelo, nada gravado")
    void idModeloInvalido() {
        var resposta = api.post("/modelos", "{\"idModelo\":\"comp pix\",\"descricao\":\"x\"}",
                comChave()).status(400).cumpreContrato("ProblemDetails");
        assertEquals(List.of("idModelo"), resposta.parametros());
    }

    @Test
    @DisplayName("Lock do idModelo retido por outra sessão além do lock_timeout: 503 com Retry-After, nada gravado")
    void lockDoIdModeloRetido() throws Exception {
        try {
            try (var conexao = BancoDeTeste.conexaoAdmin()) {
                conexao.setAutoCommit(false);
                try (var trava = conexao.prepareStatement("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))")) {
                    trava.setString(1, "catalogo.modelo:MODTRAVA");
                    trava.executeQuery().close();
                }
                long inicio = System.nanoTime();
                var resposta = api.post("/modelos", "{\"idModelo\":\"MODTRAVA\",\"descricao\":\"x\"}", comChave())
                        .status(503).cumpreContrato("ProblemDetails").semDetalhesInternos();
                long ms = (System.nanoTime() - inicio) / 1_000_000L;
                assertTrue(resposta.cabecalho("Retry-After").matches("[1-9][0-9]*"), resposta.cabecalho("Retry-After"));
                assertTrue(ms >= 1_900, "respondeu antes do lock_timeout: " + ms + " ms");
                assertTrue(ms < 4_000, "deveria responder logo após o lock_timeout: " + ms + " ms");
                conexao.rollback();
            }
            // lock solto: a mesma criação passa
            api.post("/modelos", "{\"idModelo\":\"MODTRAVA\",\"descricao\":\"x\"}", comChave()).status(201);
        } finally {
            Admin.executar("DELETE FROM catalogo.modelo WHERE id_modelo = 'MODTRAVA'");
        }
    }

    @Test
    @DisplayName("GET do modelo com ETag; versão inexistente: 404")
    void consultar() {
        api.get("/modelos/COMPPIX/versoes/3").status(200).cumpreContrato("Modelo").etag();
        api.get("/modelos/COMPPIX/versoes/999").status(404).cumpreContrato("ProblemDetails");
    }

    @Test
    @DisplayName("Trocar descrição e template de rascunho: 200, novo ETag e dataHoraAtualizacao renovada")
    void trocarDescricaoETemplate() {
        var criado = criarModelo("MODALT", null, null).r().status(201);
        String te = criarEstrutural("Estrutura MODALT");
        var alterado = api.patch("/modelos/MODALT/versoes/1", "{\"descricao\":\"revisada\",\"idTemplateEstrutural\":\""
                + te + "\"}", ifMatch(criado.etag())).status(200).cumpreContrato("Modelo");
        assertNotEquals(criado.etag(), alterado.etag());
        assertEquals("revisada", alterado.json().get("descricao").asString());
        assertEquals(te, alterado.json().get("idTemplateEstrutural").asString());
        assertNotEquals(criado.json().get("dataHoraAtualizacao").asString(),
                alterado.json().get("dataHoraAtualizacao").asString());
    }

    @Test
    @DisplayName("Desvincular parte: idTemplateVariavel null → 200 com o template variável nulo")
    void desvincular() {
        String tv = criarVariavel("Variáveis MODDESV");
        var criado = criarModelo("MODDESV", null, tv).r().status(201);
        var alterado = api.patch("/modelos/MODDESV/versoes/1", "{\"idTemplateVariavel\":null}",
                ifMatch(criado.etag())).status(200).cumpreContrato("Modelo");
        assertTrue(alterado.json().get("idTemplateVariavel").isNull());
    }

    @Test
    @DisplayName("Modelo publicado (COMPPIX v2): 409 e nada muda")
    void publicado() {
        String etag = api.get("/modelos/COMPPIX/versoes/2").status(200).etag();
        api.patch("/modelos/COMPPIX/versoes/2", "{\"descricao\":\"x\"}", ifMatch(etag)).status(409)
                .cumpreContrato("ProblemDetails").semDetalhesInternos();
        assertNotEquals("x", Admin.valor("SELECT descricao FROM catalogo.modelo WHERE id_modelo = 'COMPPIX' "
                + "AND versao = 2"));
    }

    @Test
    @DisplayName("Modelo inexistente (COMPPIX v999): 404")
    void inexistente() {
        api.patch("/modelos/COMPPIX/versoes/999", "{\"descricao\":\"x\"}", ifMatch("\"0\"")).status(404)
                .cumpreContrato("ProblemDetails");
    }

    @Test
    @DisplayName("Tentar publicar pelo PATCH (situacao = ATIVO): 400 e a situação não muda")
    void publicarPeloPatch() {
        var criado = criarModelo("MODPUB", null, null).r().status(201);
        var resposta = api.patch("/modelos/MODPUB/versoes/1", "{\"situacao\":\"ATIVO\"}", ifMatch(criado.etag()))
                .status(400).cumpreContrato("ProblemDetails");
        assertEquals(List.of("situacao"), resposta.parametros());
        assertEquals("RASCUNHO", Admin.valor("SELECT situacao FROM catalogo.modelo WHERE id_modelo = 'MODPUB'"));
    }

    @Test
    @DisplayName("If-Match: ausente 428; desatualizado 412; '*' ou lista 400 — nada muda")
    void ifMatch() {
        var criado = criarModelo("MODIFM", null, null).r().status(201);
        String caminho = "/modelos/MODIFM/versoes/1";
        api.patch(caminho, "{\"descricao\":\"x\"}", Map.of()).status(428).cumpreContrato("ProblemDetails");
        api.patch(caminho, "{\"descricao\":\"x\"}", ifMatch("\"7\"")).status(412).cumpreContrato("ProblemDetails");
        api.patch(caminho, "{\"descricao\":\"x\"}", ifMatch("*")).status(400).cumpreContrato("ProblemDetails");
        api.patch(caminho, "{\"descricao\":\"x\"}", ifMatch("\"0\", \"1\"")).status(400)
                .cumpreContrato("ProblemDetails");
        assertEquals(criado.etag(), api.get(caminho).status(200).etag());
    }
}
