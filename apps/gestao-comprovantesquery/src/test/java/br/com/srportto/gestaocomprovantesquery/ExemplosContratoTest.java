package br.com.srportto.gestaocomprovantesquery;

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
 * Os exemplos de resposta do {@code openapi.yaml} cumprem os próprios schemas, e os schemas das listagens de campos
 * e templates recusam o que o domínio não admite.
 */
class ExemplosContratoTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** Exemplo encontrado no contrato: onde está, o schema que deve cumprir e o corpo. */
    private record Exemplo(String onde, String schema, String corpo) {
    }

    /** Percorre paths → operação → resposta → conteúdo e junta todo exemplo cujo schema é um $ref nomeado. */
    private static List<Exemplo> exemplos() {
        JsonNode documento = ContratoOpenApi.documento();
        var encontrados = new ArrayList<Exemplo>();
        for (Map.Entry<String, JsonNode> caminho : documento.get("paths").properties()) {
            for (Map.Entry<String, JsonNode> operacao : caminho.getValue().properties()) {
                for (Map.Entry<String, JsonNode> resposta : operacao.getValue().path("responses").properties()) {
                    JsonNode definicao = resolver(documento, resposta.getValue());
                    String onde = operacao.getKey() + " " + caminho.getKey() + " " + resposta.getKey();
                    for (JsonNode conteudo : definicao.path("content")) {
                        juntar(onde, conteudo, encontrados);
                    }
                }
            }
        }
        return encontrados;
    }

    private static JsonNode resolver(JsonNode documento, JsonNode no) {
        if (!no.has("$ref")) {
            return no;
        }
        JsonNode alvo = documento;
        for (String parte : no.get("$ref").asString().substring(2).split("/")) {
            alvo = alvo.get(parte);
        }
        return alvo;
    }

    private static void juntar(String onde, JsonNode conteudo, List<Exemplo> encontrados) {
        String ref = conteudo.path("schema").path("$ref").asString("");
        if (!ref.startsWith("#/components/schemas/")) {
            return;
        }
        String schema = ref.substring("#/components/schemas/".length());
        if (conteudo.has("example")) {
            encontrados.add(new Exemplo(onde, schema, JSON.writeValueAsString(conteudo.get("example"))));
        }
        for (Map.Entry<String, JsonNode> exemplo : conteudo.path("examples").properties()) {
            encontrados.add(new Exemplo(onde + " [" + exemplo.getKey() + "]", schema,
                    JSON.writeValueAsString(exemplo.getValue().get("value"))));
        }
    }

    @Test
    @DisplayName("Todo exemplo de resposta do contrato cumpre o schema da resposta")
    void exemplosCumpremOsSchemas() {
        var exemplos = exemplos();
        var falhas = new ArrayList<String>();
        for (Exemplo exemplo : exemplos) {
            var erros = ContratoOpenApi.validar(exemplo.schema(), exemplo.corpo());
            if (!erros.isEmpty()) {
                falhas.add(exemplo.onde() + " (" + exemplo.schema() + "): " + erros);
            }
        }
        assertEquals(List.of(), falhas);

        // Os exemplos das rotas novas existem e foram validados (cobrem também os schemas aninhados).
        Set<String> schemas = new TreeSet<>();
        exemplos.forEach(e -> schemas.add(e.schema()));
        assertTrue(schemas.containsAll(Set.of("PaginaCampos", "PaginaTemplates", "TemplateEstruturalDetalhe",
                "TemplateVariavelDetalhe")), schemas.toString());
    }

    private static final String TEMPLATE_RESUMO = "{\"idTemplate\":\"0190a1b2-0000-7000-8000-000000000011\","
            + "\"nome\":\"Estrutura PIX v3 (rascunho)\",\"descricao\":null,\"situacao\":\"%s\","
            + "\"quantidadeCampos\":4,\"quantidadeModelosQueUsam\":1,\"possuiIndexador1\":true,"
            + "\"dataHoraAtualizacao\":\"2026-11-22T15:00:00-03:00\"}";

    @Test
    @DisplayName("TemplateResumo aceita RASCUNHO e PUBLICADO e recusa situação de modelo (ATIVO)")
    void templateResumoRecusaSituacaoDeModelo() {
        assertEquals(List.of(), ContratoOpenApi.validar("TemplateResumo", TEMPLATE_RESUMO.formatted("RASCUNHO")));
        assertEquals(List.of(), ContratoOpenApi.validar("TemplateResumo", TEMPLATE_RESUMO.formatted("PUBLICADO")));
        var erros = ContratoOpenApi.validar("TemplateResumo", TEMPLATE_RESUMO.formatted("ATIVO"));
        // a mensagem do validador é localizada e não cita a propriedade: confere-se a enumeração recusada
        assertEquals(1, erros.size(), erros.toString());
        assertTrue(erros.getFirst().contains("RASCUNHO") && erros.getFirst().contains("PUBLICADO"), erros.toString());
    }

    @Test
    @DisplayName("TemplateResumo exige quantidadeCampos inteiro e não negativo")
    void quantidadeCampos() {
        var semQuantidade = TEMPLATE_RESUMO.formatted("RASCUNHO").replace("\"quantidadeCampos\":4,", "");
        assertFalse(ContratoOpenApi.validar("TemplateResumo", semQuantidade).isEmpty());
        var negativa = TEMPLATE_RESUMO.formatted("RASCUNHO").replace("\"quantidadeCampos\":4", "\"quantidadeCampos\":-1");
        assertFalse(ContratoOpenApi.validar("TemplateResumo", negativa).isEmpty());
    }

    @Test
    @DisplayName("CampoResumo aceita descricaoBase nula e recusa tipoDado fora do domínio")
    void campoResumo() {
        var campo = "{\"idCampo\":13,\"nomeCampo\":\"chave_pix_recebedor\",\"tipoDado\":\"%s\","
                + "\"descricaoBase\":null,\"dataHoraAtualizacao\":\"2026-11-22T15:00:00-03:00\"}";
        assertEquals(List.of(), ContratoOpenApi.validar("CampoResumo", campo.formatted("TEXTO")));
        assertFalse(ContratoOpenApi.validar("CampoResumo", campo.formatted("MOEDA")).isEmpty());
    }

    @Test
    @DisplayName("ModeloReferencia exige idModelo, versao e situacao de modelo")
    void modeloReferencia() {
        assertEquals(List.of(), ContratoOpenApi.validar("ModeloReferencia",
                "{\"idModelo\":\"COMPPIX\",\"versao\":2,\"situacao\":\"ATIVO\"}"));
        assertFalse(ContratoOpenApi.validar("ModeloReferencia",
                "{\"idModelo\":\"COMPPIX\",\"versao\":2,\"situacao\":\"PUBLICADO\"}").isEmpty());
        assertFalse(ContratoOpenApi.validar("ModeloReferencia", "{\"idModelo\":\"COMPPIX\",\"versao\":2}").isEmpty());
    }

    @Test
    @DisplayName("Detalhe do template exige modelosQueUsam e o indicador de truncamento")
    void detalheExigeModelosQueUsam() {
        var detalhe = "{\"idTemplate\":\"0190a1b2-0000-7000-8000-000000000031\",\"nome\":\"x\",\"descricao\":null,"
                + "\"situacao\":\"RASCUNHO\",\"dataHoraCriacao\":\"2026-11-22T15:00:00-03:00\","
                + "\"dataHoraAtualizacao\":\"2026-11-22T15:00:00-03:00\",\"campos\":[]%s}";
        assertEquals(List.of(), ContratoOpenApi.validar("TemplateVariavelDetalhe",
                detalhe.formatted(",\"modelosQueUsam\":[],\"modelosQueUsamTruncado\":false")));
        assertFalse(ContratoOpenApi.validar("TemplateVariavelDetalhe", detalhe.formatted("")).isEmpty());
    }
}
