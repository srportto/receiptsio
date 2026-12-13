package br.com.srportto.gestaocomprovantescommand;

import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SchemaRegistryConfig;
import com.networknt.schema.SpecificationVersion;
import java.net.http.HttpHeaders;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * Valida respostas contra {@code docs/contratos-rest/gestao-comprovantescommand/openapi.yaml}, a fonte da verdade do
 * contrato (a aplicação não tem anotações OpenAPI).
 *
 * <p>{@link #conferir} é chamado pelo {@link ClienteApi} em TODA resposta: acha a operação do contrato pelo método e
 * pelo caminho, exige que o status esteja documentado, que os headers obrigatórios (ETag, Location, Retry-After)
 * estejam presentes, que o Content-Type seja o declarado e que o corpo cumpra o schema. Assim a validação não depende
 * de cada teste lembrar de chamá-la. Rota fora do contrato falha, salvo as operacionais listadas em
 * {@link #rotaForaDoContratoIntencional}.
 *
 * <p>O OpenAPI 3.1 usa JSON Schema 2020-12. Cada schema nomeado vira a raiz de um documento que carrega
 * {@code components} junto, para que os {@code $ref} internos continuem resolvendo.
 */
public final class ContratoOpenApi {

    private static final Path ARQUIVO = Path.of("").toAbsolutePath()
            .resolve("../../docs/contratos-rest/gestao-comprovantescommand/openapi.yaml").normalize();

    private static final JsonMapper JSON = JsonMapper.builder().build();
    /** No 2020-12 o {@code format} é só anotação por padrão; aqui vira asserção (date-time, uuid, int64...). */
    private static final SchemaRegistry REGISTRO = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
            registro -> registro.schemaRegistryConfig(
                    SchemaRegistryConfig.builder().formatAssertionsEnabled(true).build()));
    private static final JsonNode DOCUMENTO = carregar();
    private static final String COMPONENTES = JSON.writeValueAsString(DOCUMENTO.get("components"));

    private ContratoOpenApi() {
    }

    private static JsonNode carregar() {
        if (!Files.isRegularFile(ARQUIVO)) {
            throw new IllegalStateException("Contrato não encontrado: " + ARQUIVO);
        }
        return YAMLMapper.builder().build().readTree(ARQUIVO.toFile());
    }

    /** O documento inteiro, para testes que percorrem o contrato (camelCase). */
    public static JsonNode documento() {
        return DOCUMENTO;
    }

    /** Erros de validação do corpo contra o schema nomeado; lista vazia significa que o corpo cumpre o contrato. */
    public static List<String> validar(String nomeSchema, String corpoJson) {
        String raiz = "{\"$schema\":\"https://json-schema.org/draft/2020-12/schema\","
                + "\"$ref\":\"#/components/schemas/" + nomeSchema + "\",\"components\":" + COMPONENTES + "}";
        Schema schema = REGISTRO.getSchema(raiz);
        return schema.validate(JSON.readTree(corpoJson)).stream().map(Error::getMessage).toList();
    }

    /** Confere uma resposta HTTP contra a operação do contrato; lança AssertionError na primeira divergência. */
    public static void conferir(String metodo, String caminho, int status, HttpHeaders cabecalhos, String corpo) {
        String rota = caminho.split("\\?")[0];
        JsonNode operacao = operacao(metodo, rota);
        if (operacao == null) {
            if (rotaForaDoContratoIntencional(rota)) {
                return;
            }
            throw new AssertionError("rota fora do contrato: " + metodo + " " + rota);
        }
        String onde = metodo + " " + caminho + " → " + status;
        JsonNode resposta = operacao.path("responses").get(String.valueOf(status));
        if (resposta == null) {
            throw new AssertionError(onde + ": status não documentado no contrato. Corpo: " + corpo);
        }
        resposta = resolver(resposta);
        for (Map.Entry<String, JsonNode> cabecalho : resposta.path("headers").properties()) {
            boolean obrigatorio = resolver(cabecalho.getValue()).path("required").asBoolean(false);
            if (obrigatorio && cabecalhos.firstValue(cabecalho.getKey()).isEmpty()) {
                throw new AssertionError(onde + ": header obrigatório ausente: " + cabecalho.getKey());
            }
        }
        JsonNode conteudo = resposta.path("content");
        if (conteudo.isEmpty()) {
            return;
        }
        Map.Entry<String, JsonNode> midia = conteudo.properties().iterator().next();
        String tipoRecebido = cabecalhos.firstValue("Content-Type").orElse("");
        if (!tipoRecebido.startsWith(midia.getKey())) {
            throw new AssertionError(onde + ": Content-Type " + tipoRecebido + ", contrato diz " + midia.getKey());
        }
        String referencia = midia.getValue().path("schema").path("$ref").asString();
        String schema = referencia.substring(referencia.lastIndexOf('/') + 1);
        List<String> erros = validar(schema, corpo);
        if (!erros.isEmpty()) {
            throw new AssertionError(onde + ": corpo fora do schema " + schema + ": " + erros + ". Corpo: " + corpo);
        }
    }

    /**
     * Rotas deliberadamente fora do contrato de negócio: operacionais (actuator e o smoke {@code /disponibilidade}) e
     * o controller de eco definido só nos testes ({@code EntradaEstritaTest}).
     */
    private static boolean rotaForaDoContratoIntencional(String rota) {
        return rota.startsWith("/actuator/") || rota.equals("/actuator") || rota.equals("/disponibilidade")
                || rota.equals("/eco") || rota.equals("/explode");
    }

    private static JsonNode operacao(String metodo, String rota) {
        for (Map.Entry<String, JsonNode> caminho : DOCUMENTO.path("paths").properties()) {
            String padrao = caminho.getKey().replaceAll("\\{[^/]+}", "[^/]+");
            if (rota.matches(padrao)) {
                return caminho.getValue().get(metodo.toLowerCase(java.util.Locale.ROOT));
            }
        }
        return null;
    }

    /** Segue um {@code $ref} interno ({@code #/components/...}). */
    private static JsonNode resolver(JsonNode no) {
        if (!no.has("$ref")) {
            return no;
        }
        JsonNode alvo = DOCUMENTO;
        for (String parte : no.get("$ref").asString().substring(2).split("/")) {
            alvo = alvo.path(parte);
        }
        return alvo;
    }
}
