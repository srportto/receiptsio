package br.com.srportto.gestaocomprovantescommand;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Exemplos do contrato da command são válidos contra os próprios schemas, e as regras das rotas novas (clone,
 * publicação, PATCH do template variável, criação sem {@code versao} e emissão de comprovantes) são aplicadas
 * pelo validador.
 */
class ExemplosContratoTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Set<String> METODOS = Set.of("get", "put", "post", "patch", "delete");

    @Test
    @DisplayName("Todo exemplo de requisição e de resposta cumpre o schema nomeado; exemplos das rotas novas existem")
    void exemplosCumpremOsSchemas() {
        JsonNode documento = ContratoOpenApi.documento();
        List<String> falhas = new ArrayList<>();
        Set<String> validados = new TreeSet<>();

        for (Map.Entry<String, JsonNode> caminho : documento.path("paths").properties()) {
            for (Map.Entry<String, JsonNode> operacao : caminho.getValue().properties()) {
                if (!METODOS.contains(operacao.getKey())) {
                    continue;
                }
                String rota = operacao.getKey().toUpperCase(java.util.Locale.ROOT) + " " + caminho.getKey();
                JsonNode requisicao = operacao.getValue().path("requestBody");
                if (!requisicao.isMissingNode()) {
                    conferirMidias(rota + " (requisição)", resolver(documento, requisicao).path("content"),
                            falhas, validados);
                }
                for (Map.Entry<String, JsonNode> resposta : operacao.getValue().path("responses").properties()) {
                    JsonNode alvo = resolver(documento, resposta.getValue());
                    conferirMidias(rota + " " + resposta.getKey(), alvo.path("content"), falhas, validados);
                }
            }
        }

        assertEquals(List.of(), falhas);
        assertTrue(validados.containsAll(List.of(
                "POST /modelos 201",
                "POST /modelos 409",
                "POST /modelos/{idModelo}/versoes/{versao}/clones (requisição)",
                "POST /modelos/{idModelo}/versoes/{versao}/clones 201",
                "POST /modelos/{idModelo}/versoes/{versao}/clones 422",
                "POST /modelos/{idModelo}/versoes/{versao}/publicacao 200",
                "POST /modelos/{idModelo}/versoes/{versao}/publicacao 409",
                "POST /modelos/{idModelo}/versoes/{versao}/publicacao 422",
                "PATCH /templates-variaveis/{idTemplate} (requisição)",
                "PATCH /templates-variaveis/{idTemplate} 200",
                "PATCH /templates-variaveis/{idTemplate} 409",
                "POST /templates-estruturais (requisição)",
                "POST /templates-estruturais 422",
                "POST /templates-variaveis 422",
                "POST /comprovantes (requisição)",
                "POST /comprovantes 201",
                "POST /comprovantes 400",
                "POST /comprovantes 409")),
                "exemplos das rotas novas não encontrados: " + validados);
    }

    @Test
    @DisplayName("ComprovanteEmissao de exemplo válido passa; corpo fora do contrato é recusado (entrada estrita)")
    void exemplosComprovanteEmissao() {
        String valido = "{\"idModelo\":\"COMPPIX\",\"versao\":2,"
                + "\"valores\":{\"id_transacao\":\"019ac9a0-7b1e-7c3d-9f00-0000000000e1\",\"valor\":\"150.00\"}}";
        assertEquals(List.of(), ContratoOpenApi.validar("ComprovanteEmissao", valido));
        // Propriedade desconhecida no corpo de emissão é recusada (ex.: snake_case ou sobra de rascunho)
        assertFalse(ContratoOpenApi.validar("ComprovanteEmissao",
                "{\"idModelo\":\"COMPPIX\",\"versao\":2,\"valores\":{},\"situacao\":\"ATIVO\"}").isEmpty());
        // valores é obrigatório: emissão sem nenhum valor não existe
        assertFalse(ContratoOpenApi.validar("ComprovanteEmissao",
                "{\"idModelo\":\"COMPPIX\",\"versao\":2}").isEmpty());
    }

    @Test
    @DisplayName("ModeloCriacao sem versao é aceito; com versao é recusado (BREAKING)")
    void modeloCriacaoSemVersao() {
        assertEquals(List.of(), ContratoOpenApi.validar("ModeloCriacao",
                "{\"idModelo\":\"COMPDOC\",\"descricao\":\"Comprovante de DOC\"}"));
        assertFalse(ContratoOpenApi.validar("ModeloCriacao",
                "{\"idModelo\":\"COMPDOC\",\"versao\":1,\"descricao\":\"Comprovante de DOC\"}").isEmpty());
    }

    @Test
    @DisplayName("ClonagemModelo aceita vazio e com descricao; propriedade desconhecida é recusada")
    void clonagemModelo() {
        assertEquals(List.of(), ContratoOpenApi.validar("ClonagemModelo", "{}"));
        assertEquals(List.of(), ContratoOpenApi.validar("ClonagemModelo", "{\"descricao\":\"PIX v4 com QR\"}"));
        assertFalse(ContratoOpenApi.validar("ClonagemModelo", "{\"nome\":\"x\"}").isEmpty());
    }

    @Test
    @DisplayName("ClonagemModelo recusa descricao vazia ou só de espaços, como ModeloCriacao")
    void clonagemModeloDescricaoVaziaRecusada() {
        assertFalse(ContratoOpenApi.validar("ClonagemModelo", "{\"descricao\":\"\"}").isEmpty());
        assertFalse(ContratoOpenApi.validar("ClonagemModelo", "{\"descricao\":\"   \"}").isEmpty());
    }

    @Test
    @DisplayName("ClonagemModelo aceita os ids de template opcionais; null explícito é recusado (não nulável)")
    void clonagemModeloTemplates() {
        String id = "019ad0c0-0000-7000-8000-000000000402";
        assertEquals(List.of(), ContratoOpenApi.validar("ClonagemModelo",
                "{\"idTemplateVariavel\":\"" + id + "\"}"));
        assertEquals(List.of(), ContratoOpenApi.validar("ClonagemModelo",
                "{\"idTemplateEstrutural\":\"" + id + "\",\"idTemplateVariavel\":\"" + id + "\"}"));
        assertFalse(ContratoOpenApi.validar("ClonagemModelo", "{\"idTemplateVariavel\":null}").isEmpty());
        assertFalse(ContratoOpenApi.validar("ClonagemModelo", "{\"idTemplateEstrutural\":null}").isEmpty());
        assertFalse(ContratoOpenApi.validar("ClonagemModelo", "{\"idTemplateVariavel\":\"nao-e-uuid\"}").isEmpty());
    }

    @Test
    @DisplayName("TemplateCriacao aceita idTemplateOrigem opcional (não nulo); TemplateAlteracao não o aceita")
    void templateCriacaoOrigem() {
        String id = "019ad0c0-0000-7000-8000-000000000501";
        assertEquals(List.of(), ContratoOpenApi.validar("TemplateCriacao",
                "{\"nome\":\"Estrutura DOC v1\",\"idTemplateOrigem\":\"" + id + "\"}"));
        assertFalse(ContratoOpenApi.validar("TemplateCriacao",
                "{\"nome\":\"Estrutura DOC v1\",\"idTemplateOrigem\":null}").isEmpty());
        assertFalse(ContratoOpenApi.validar("TemplateAlteracao",
                "{\"idTemplateOrigem\":\"" + id + "\"}").isEmpty());
    }

    /** Valida cada exemplo ({@code example} ou {@code examples.*.value}) de cada mídia contra o schema nomeado. */
    private static void conferirMidias(String rota, JsonNode midias, List<String> falhas, Set<String> validados) {
        for (Map.Entry<String, JsonNode> midia : midias.properties()) {
            String referencia = midia.getValue().path("schema").path("$ref").asString();
            if (!referencia.startsWith("#/components/schemas/")) {
                falhas.add(rota + ": schema sem $ref nomeado");
                continue;
            }
            String schema = referencia.substring(referencia.lastIndexOf('/') + 1);
            List<JsonNode> exemplos = new ArrayList<>();
            if (midia.getValue().has("example")) {
                exemplos.add(midia.getValue().get("example"));
            }
            for (Map.Entry<String, JsonNode> nomeado : midia.getValue().path("examples").properties()) {
                exemplos.add(resolver(ContratoOpenApi.documento(), nomeado.getValue()).path("value"));
            }
            for (JsonNode exemplo : exemplos) {
                validados.add(rota);
                List<String> erros = ContratoOpenApi.validar(schema, JSON.writeValueAsString(exemplo));
                if (!erros.isEmpty()) {
                    falhas.add(rota + " fora do schema " + schema + ": " + erros);
                }
            }
        }
    }

    /** Segue um {@code $ref} interno ({@code #/components/...}); o próprio nó quando não há {@code $ref}. */
    private static JsonNode resolver(JsonNode documento, JsonNode no) {
        if (!no.has("$ref")) {
            return no;
        }
        JsonNode alvo = documento;
        for (String parte : no.get("$ref").asString().substring(2).split("/")) {
            alvo = alvo.path(parte);
        }
        return alvo;
    }
}
