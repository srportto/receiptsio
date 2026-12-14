package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.infrastructure.persistence.Admin;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * Requirements "Criar template", "Alterar template estrutural enquanto rascunho", "Correlacionar campos com template
 * enquanto rascunho", "Consultar recurso editável" e "Concorrência otimista nas alterações".
 */
class TemplatesApiTest extends ApiTest {

    private static List<String> camposPorOrdem(JsonNode template) {
        var nomes = new ArrayList<String>();
        template.get("campos").forEach(c -> nomes.add(c.get("nomeCampo").asString() + ":"
                + (c.get("posicaoIndexador").isNull() ? "-" : c.get("posicaoIndexador").asString())));
        return nomes;
    }

    @Test
    @DisplayName("Template estrutural novo: 201, RASCUNHO, campos vazio, Location e ETag")
    void criarEstrutural() {
        var resposta = api.post("/templates-estruturais", "{\"nome\":\"Estrutura DOC v1\"}", comChave()).status(201)
                .cumpreContrato("TemplateEstrutural");
        var json = resposta.json();
        assertEquals("/templates-estruturais/" + json.get("idTemplate").asString(), resposta.cabecalho("Location"));
        assertEquals("\"0\"", resposta.etag());
        assertEquals("RASCUNHO", json.get("situacao").asString());
        assertTrue(json.get("campos").isEmpty());
    }

    @Test
    @DisplayName("Template variável novo sem descrição: 201 com descricao nula")
    void criarVariavel() {
        var json = api.post("/templates-variaveis", "{\"nome\":\"Variáveis DOC v1\"}", comChave()).status(201)
                .cumpreContrato("TemplateVariavel").json();
        assertTrue(json.get("descricao").isNull());
    }

    @Test
    @DisplayName("Nome em branco: 400 apontando nome")
    void nomeEmBranco() {
        assertEquals(List.of("nome"), api.post("/templates-estruturais", "{\"nome\":\"   \"}", comChave())
                .status(400).cumpreContrato("ProblemDetails").parametros());
    }

    @Test
    @DisplayName("Renomear rascunho com o ETag atual: 200, novo nome e novo ETag")
    void renomear() {
        String id = criarEstrutural("Estrutura renomear");
        String etag = etagEstrutural(id);
        var resposta = api.patch("/templates-estruturais/" + id, "{\"nome\":\"Estrutura renomeada\",\"descricao\":null}",
                ifMatch(etag)).status(200).cumpreContrato("TemplateEstrutural");
        assertEquals("Estrutura renomeada", resposta.json().get("nome").asString());
        assertNotEquals(etag, resposta.etag());
    }

    @Test
    @DisplayName("Renomear template publicado (estrutural do COMPTED v1): 409, crie outro template")
    void renomearPublicado() {
        String id = templateEstruturalDe("COMPTED", 1);
        api.patch("/templates-estruturais/" + id, "{\"nome\":\"x\"}", ifMatch(etagEstrutural(id))).status(409)
                .cumpreContrato("ProblemDetails").semDetalhesInternos();
    }

    @Test
    @DisplayName("Incluir três campos num template vazio: 200, ordem crescente, novo ETag")
    void incluirCampos() {
        String id = criarEstrutural("Estrutura incluir");
        String etag = etagEstrutural(id);
        var resposta = api.put("/templates-estruturais/" + id + "/campos", lista(item("valor", 3, false, null),
                item("id_transacao", 1, false, 1), item("data_hora_transacao", 2, false, null)), ifMatch(etag))
                .status(200).cumpreContrato("TemplateEstrutural");
        assertEquals(List.of("id_transacao:1", "data_hora_transacao:-", "valor:-"), camposPorOrdem(resposta.json()));
        assertNotEquals(etag, resposta.etag());
    }

    @Test
    @DisplayName("Trocar ordens e indexadores entre dois campos numa só chamada: 200 com a troca")
    void trocarOrdemEIndexadores() {
        String id = criarEstrutural("Estrutura troca");
        String etag = api.put("/templates-estruturais/" + id + "/campos", lista(item("id_transacao", 1, false, 1),
                item("chave_pix_recebedor", 2, false, 2)), ifMatch(etagEstrutural(id))).status(200).etag();
        var resposta = api.put("/templates-estruturais/" + id + "/campos", lista(item("id_transacao", 2, false, 2),
                item("chave_pix_recebedor", 1, false, 1)), ifMatch(etag)).status(200)
                .cumpreContrato("TemplateEstrutural");
        assertEquals(List.of("chave_pix_recebedor:1", "id_transacao:2"), camposPorOrdem(resposta.json()));
    }

    @Test
    @DisplayName("Retirar campo da lista: 200 e o campo deixa o template")
    void retirarCampo() {
        String id = criarEstrutural("Estrutura retirar");
        String etag = api.put("/templates-estruturais/" + id + "/campos", lista(item("id_transacao", 1, false, 1),
                item("valor", 2, false, null)), ifMatch(etagEstrutural(id))).status(200).etag();
        var resposta = api.put("/templates-estruturais/" + id + "/campos", lista(item("id_transacao", 1, false, 1)),
                ifMatch(etag)).status(200).cumpreContrato("TemplateEstrutural");
        assertEquals(List.of("id_transacao:1"), camposPorOrdem(resposta.json()));
    }

    @Test
    @DisplayName("Ordem repetida e campo repetido: 400 apontando os itens")
    void repetidos() {
        String id = criarEstrutural("Estrutura repetidos");
        String etag = etagEstrutural(id);
        assertEquals(List.of("campos[0].ordem", "campos[1].ordem"), api.put("/templates-estruturais/" + id
                + "/campos", lista(item("valor", 3, false, null), item("id_transacao", 3, false, null)), ifMatch(etag))
                .status(400).cumpreContrato("ProblemDetails").parametros());
        assertEquals(List.of("campos[0].idCampo", "campos[1].idCampo"), api.put("/templates-estruturais/" + id
                + "/campos", lista(item("valor", 1, false, null), item("valor", 2, false, null)), ifMatch(etag))
                .status(400).cumpreContrato("ProblemDetails").parametros());
    }

    @Test
    @DisplayName("Indexador que aceita nulo: 400 apontando o item")
    void indexadorAceitaNulo() {
        String id = criarEstrutural("Estrutura indexador nulo");
        assertEquals(List.of("campos[0].aceitaNuloVazio"), api.put("/templates-estruturais/" + id + "/campos",
                lista(item("id_transacao", 1, true, 1)), ifMatch(etagEstrutural(id))).status(400)
                .cumpreContrato("ProblemDetails").parametros());
    }

    @Test
    @DisplayName("Indexador no template variável: 400 apontando o item")
    void indexadorNoVariavel() {
        String id = criarVariavel("Variáveis indexador");
        String etag = api.get("/templates-variaveis/" + id).status(200).etag();
        assertEquals(List.of("campos[0].posicaoIndexador"), api.put("/templates-variaveis/" + id + "/campos",
                lista(item("valor", 1, false, 1)), ifMatch(etag)).status(400).cumpreContrato("ProblemDetails")
                .parametros());
    }

    @Test
    @DisplayName("Campo inexistente: 422 apontando o item e nenhuma associação muda")
    void campoInexistente() {
        String id = criarEstrutural("Estrutura campo inexistente");
        String etag = api.put("/templates-estruturais/" + id + "/campos", lista(item("valor", 1, false, null)),
                ifMatch(etagEstrutural(id))).status(200).etag();
        var resposta = api.put("/templates-estruturais/" + id + "/campos", lista(item("valor", 1, false, null),
                "{\"idCampo\":9999999,\"ordem\":2,\"aceitaNuloVazio\":true}"), ifMatch(etag)).status(422)
                .cumpreContrato("ProblemDetails");
        assertEquals(List.of("campos[1].idCampo"), resposta.parametros());
        var atual = api.get("/templates-estruturais/" + id).status(200);
        assertEquals(etag, atual.etag());
        assertEquals(List.of("valor:-"), camposPorOrdem(atual.json()));
    }

    @Test
    @DisplayName("Lista no template variável publicado (COMPPIX v2): 409 e nada muda")
    void variavelPublicado() {
        String id = templateVariavelDe("COMPPIX", 2);
        var antes = api.get("/templates-variaveis/" + id).status(200).cumpreContrato("TemplateVariavel");
        api.put("/templates-variaveis/" + id + "/campos", lista(item("valor", 1, false, null)), ifMatch(antes.etag()))
                .status(409).cumpreContrato("ProblemDetails").semDetalhesInternos();
        assertEquals(antes.corpo(), api.get("/templates-variaveis/" + id).status(200).corpo());
    }

    @Test
    @DisplayName("Mesmo campo no template estrutural e no variável: as duas operações são aceitas")
    void mesmoCampoNosDois() {
        String te = criarEstrutural("Estrutura mesmo campo");
        String tv = criarVariavel("Variáveis mesmo campo");
        api.put("/templates-estruturais/" + te + "/campos", lista(item("data_hora_transacao", 1, false, null)),
                ifMatch(etagEstrutural(te))).status(200).cumpreContrato("TemplateEstrutural");
        api.put("/templates-variaveis/" + tv + "/campos", lista(item("data_hora_transacao", 1, false, null)),
                ifMatch(api.get("/templates-variaveis/" + tv).etag())).status(200).cumpreContrato("TemplateVariavel");
    }

    @Test
    @DisplayName("Consultar o template estrutural do COMPPIX v3: 200, RASCUNHO, campos em ordem e ETag")
    void consultarSeed() {
        var resposta = api.get("/templates-estruturais/" + templateEstruturalDe("COMPPIX", 3)).status(200)
                .cumpreContrato("TemplateEstrutural");
        resposta.etag();
        assertEquals("RASCUNHO", resposta.json().get("situacao").asString());
        int anterior = 0;
        for (JsonNode campo : resposta.json().get("campos")) {
            assertTrue(campo.get("ordem").asInt() > anterior);
            anterior = campo.get("ordem").asInt();
        }
    }

    @Test
    @DisplayName("Consultar UUID de template inexistente: 404")
    void consultarInexistente() {
        api.get("/templates-estruturais/" + UUID.randomUUID()).status(404).cumpreContrato("ProblemDetails");
        api.get("/templates-variaveis/" + UUID.randomUUID()).status(404).cumpreContrato("ProblemDetails");
    }

    @Test
    @DisplayName("Dois clientes leem; o segundo altera com o ETag antigo: 412 e a alteração do primeiro permanece")
    void versaoDesatualizada() {
        String id = criarEstrutural("Estrutura concorrência");
        String etagLido = etagEstrutural(id);
        api.patch("/templates-estruturais/" + id, "{\"nome\":\"Primeiro\"}", ifMatch(etagLido)).status(200);
        api.patch("/templates-estruturais/" + id, "{\"nome\":\"Segundo\"}", ifMatch(etagLido)).status(412)
                .cumpreContrato("ProblemDetails");
        assertEquals("Primeiro", api.get("/templates-estruturais/" + id).json().get("nome").asString());
    }

    @Test
    @DisplayName("PUT de campos sem If-Match: 428")
    void semIfMatch() {
        String id = criarEstrutural("Estrutura sem if-match");
        api.put("/templates-estruturais/" + id + "/campos", lista(), java.util.Map.of()).status(428)
                .cumpreContrato("ProblemDetails");
    }

    @Test
    @DisplayName("Renomear rascunho variável com o ETag atual: 200, novo nome e novo ETag")
    void renomearVariavel() {
        String id = criarVariavel("Variáveis renomear");
        String etag = api.get("/templates-variaveis/" + id).status(200).etag();
        var resposta = api.patch("/templates-variaveis/" + id, "{\"nome\":\"Variáveis renomeadas\",\"descricao\":\"d\"}",
                ifMatch(etag)).status(200).cumpreContrato("TemplateVariavel");
        assertEquals("Variáveis renomeadas", resposta.json().get("nome").asString());
        assertEquals("d", resposta.json().get("descricao").asString());
        assertNotEquals(etag, resposta.etag());
    }

    @Test
    @DisplayName("Renomear template variável publicado (COMPPIX v2): 409 e nada muda")
    void renomearVariavelPublicado() {
        String id = templateVariavelDe("COMPPIX", 2);
        var antes = api.get("/templates-variaveis/" + id).status(200).cumpreContrato("TemplateVariavel");
        api.patch("/templates-variaveis/" + id, "{\"nome\":\"x\"}", ifMatch(antes.etag())).status(409)
                .cumpreContrato("ProblemDetails").semDetalhesInternos();
        assertEquals(antes.corpo(), api.get("/templates-variaveis/" + id).status(200).corpo());
    }

    @Test
    @DisplayName("PATCH de template variável sem If-Match: 428")
    void renomearVariavelSemIfMatch() {
        String id = criarVariavel("Variáveis sem if-match");
        api.patch("/templates-variaveis/" + id, "{\"nome\":\"x\"}", java.util.Map.of()).status(428)
                .cumpreContrato("ProblemDetails");
    }

    @Test
    @DisplayName("PATCH de template variável com ETag velho: 412 e a alteração do primeiro permanece")
    void renomearVariavelVersaoDesatualizada() {
        String id = criarVariavel("Variáveis concorrência");
        String etagLido = api.get("/templates-variaveis/" + id).status(200).etag();
        api.patch("/templates-variaveis/" + id, "{\"nome\":\"Primeiro\"}", ifMatch(etagLido)).status(200);
        api.patch("/templates-variaveis/" + id, "{\"nome\":\"Segundo\"}", ifMatch(etagLido)).status(412)
                .cumpreContrato("ProblemDetails");
        assertEquals("Primeiro", api.get("/templates-variaveis/" + id).json().get("nome").asString());
    }

    // ---------------------------------------------------------------- criar template como cópia (idTemplateOrigem)

    private static String corpoCopia(String nome, String origem) {
        return "{\"nome\":\"" + nome + "\",\"idTemplateOrigem\":\"" + origem + "\"}";
    }

    private static Object situacaoEstrutural(String id) {
        return Admin.valor("SELECT situacao FROM catalogo.template_estrutural WHERE id_template_estrutural = "
                + "CAST(? AS uuid)", id);
    }

    @Test
    @DisplayName("Copiar template estrutural publicado: 201 em RASCUNHO com os campos da origem; origem intacta, mesmo ETag")
    void copiarEstruturalPublicado() {
        String origem = templateEstruturalDe("COMPPIX", 2);
        String etagAntes = etagEstrutural(origem);
        var associacoesAntes = ClonagemModeloApiTest.associacoesEstruturais(origem);
        assertFalse(associacoesAntes.isEmpty());
        var resposta = api.post("/templates-estruturais", corpoCopia("Copia PIX", origem), comChave())
                .status(201).cumpreContrato("TemplateEstrutural");
        String copia = resposta.json().get("idTemplate").asString();
        try {
            assertEquals("RASCUNHO", resposta.json().get("situacao").asString());
            assertEquals("Copia PIX", resposta.json().get("nome").asString());
            assertEquals(camposPorOrdem(api.get("/templates-estruturais/" + origem).status(200).json()),
                    camposPorOrdem(resposta.json()));
            assertEquals(associacoesAntes, ClonagemModeloApiTest.associacoesEstruturais(copia));
            assertEquals(etagAntes, etagEstrutural(origem));
            assertEquals("PUBLICADO", situacaoEstrutural(origem));
        } finally {
            ClonagemModeloApiTest.apagarTemplateEstrutural(copia);
        }
    }

    @Test
    @DisplayName("Cópia editável e independente: substituir os campos da cópia com o ETag da criação não muda a origem")
    void copiaEditavelEIndependente() {
        String origem = templateEstruturalDe("COMPPIX", 2);
        var associacoesAntes = ClonagemModeloApiTest.associacoesEstruturais(origem);
        var criado = api.post("/templates-estruturais", corpoCopia("Copia editavel", origem), comChave()).status(201);
        String copia = criado.json().get("idTemplate").asString();
        try {
            var alterado = api.put("/templates-estruturais/" + copia + "/campos",
                    lista(item("valor", 1, false, null)), ifMatch(criado.etag())).status(200)
                    .cumpreContrato("TemplateEstrutural");
            assertEquals(List.of("valor:-"), camposPorOrdem(alterado.json()));
            assertEquals(associacoesAntes, ClonagemModeloApiTest.associacoesEstruturais(origem));
        } finally {
            ClonagemModeloApiTest.apagarTemplateEstrutural(copia);
        }
    }

    @Test
    @DisplayName("Copiar template variável publicado: 201 em RASCUNHO com as associações da origem; origem intacta")
    void copiarVariavelPublicado() {
        String origem = templateVariavelDe("COMPPIX", 2);
        var associacoesAntes = ClonagemModeloApiTest.associacoesVariaveis(origem);
        assertFalse(associacoesAntes.isEmpty());
        String etagAntes = api.get("/templates-variaveis/" + origem).status(200).etag();
        var resposta = api.post("/templates-variaveis", corpoCopia("Copia variavel", origem), comChave())
                .status(201).cumpreContrato("TemplateVariavel");
        String copia = resposta.json().get("idTemplate").asString();
        try {
            assertEquals("RASCUNHO", resposta.json().get("situacao").asString());
            assertEquals(associacoesAntes, ClonagemModeloApiTest.associacoesVariaveis(copia));
            assertEquals(etagAntes, api.get("/templates-variaveis/" + origem).status(200).etag());
        } finally {
            ClonagemModeloApiTest.apagarTemplateVariavel(copia);
        }
    }

    @Test
    @DisplayName("Descrição não é herdada: a cópia sem descricao fica com descricao nula")
    void descricaoNaoHerdada() {
        String origem = api.post("/templates-estruturais", "{\"nome\":\"Origem com descricao\","
                + "\"descricao\":\"descricao da origem\"}", comChave()).status(201).json().get("idTemplate").asString();
        String copia = null;
        try {
            var resposta = api.post("/templates-estruturais", corpoCopia("Copia sem descricao", origem), comChave())
                    .status(201).cumpreContrato("TemplateEstrutural");
            copia = resposta.json().get("idTemplate").asString();
            assertTrue(resposta.json().get("descricao").isNull());
            assertEquals("descricao da origem", api.get("/templates-estruturais/" + origem).status(200).json()
                    .get("descricao").asString());
        } finally {
            if (copia != null) {
                ClonagemModeloApiTest.apagarTemplateEstrutural(copia);
            }
            ClonagemModeloApiTest.apagarTemplateEstrutural(origem);
        }
    }

    @Test
    @DisplayName("Origem inexistente: 422 apontando idTemplateOrigem e nenhum template criado")
    void origemInexistente() {
        long antes = Admin.numero("SELECT count(*) FROM catalogo.template_estrutural");
        assertEquals(List.of("idTemplateOrigem"), api.post("/templates-estruturais",
                corpoCopia("Copia sem origem", UUID.randomUUID().toString()), comChave()).status(422)
                .cumpreContrato("ProblemDetails").parametros());
        assertEquals(antes, Admin.numero("SELECT count(*) FROM catalogo.template_estrutural"));
    }

    @Test
    @DisplayName("Origem do outro tipo: estrutural informado no POST de variável responde 422 apontando idTemplateOrigem")
    void origemDoOutroTipo() {
        long antes = Admin.numero("SELECT count(*) FROM catalogo.template_variavel");
        assertEquals(List.of("idTemplateOrigem"), api.post("/templates-variaveis",
                corpoCopia("Copia do outro tipo", templateEstruturalDe("COMPPIX", 2)), comChave()).status(422)
                .cumpreContrato("ProblemDetails").parametros());
        assertEquals(antes, Admin.numero("SELECT count(*) FROM catalogo.template_variavel"));
    }

    @Test
    @DisplayName("Retry da cópia com a mesma Idempotency-Key e corpo: mesmo 201 e mesmo idTemplate, uma só cópia")
    void retryDaCopia() {
        String origem = templateEstruturalDe("COMPPIX", 2);
        var chave = comChave();
        String corpo = corpoCopia("Copia retry", origem);
        var primeira = api.post("/templates-estruturais", corpo, chave).status(201).cumpreContrato("TemplateEstrutural");
        String copia = primeira.json().get("idTemplate").asString();
        try {
            var repetida = api.post("/templates-estruturais", corpo, chave).status(201)
                    .cumpreContrato("TemplateEstrutural");
            assertEquals(primeira.corpo(), repetida.corpo());
            assertEquals(1L, Admin.numero("SELECT count(*) FROM catalogo.template_estrutural "
                    + "WHERE nome_template = 'Copia retry'"));
        } finally {
            ClonagemModeloApiTest.apagarTemplateEstrutural(copia);
        }
    }

    @Test
    @DisplayName("idTemplateOrigem nulo no POST: 400 apontando a propriedade (não nulável) e nada criado")
    void origemNula() {
        long antes = Admin.numero("SELECT count(*) FROM catalogo.template_estrutural");
        assertEquals(List.of("idTemplateOrigem"), api.post("/templates-estruturais",
                "{\"nome\":\"Copia nula\",\"idTemplateOrigem\":null}", comChave()).status(400)
                .cumpreContrato("ProblemDetails").parametros());
        assertEquals(antes, Admin.numero("SELECT count(*) FROM catalogo.template_estrutural"));
    }

    @Test
    @DisplayName("idTemplateOrigem no PATCH de template: 400 apontando a propriedade desconhecida, e nada muda")
    void origemNaAlteracao() {
        String id = criarEstrutural("Estrutura origem no patch");
        String etag = etagEstrutural(id);
        assertEquals(List.of("idTemplateOrigem"), api.patch("/templates-estruturais/" + id,
                "{\"idTemplateOrigem\":\"" + templateEstruturalDe("COMPPIX", 2) + "\"}", ifMatch(etag)).status(400)
                .cumpreContrato("ProblemDetails").parametros());
        assertEquals(etag, etagEstrutural(id));
    }
}
