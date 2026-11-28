package br.com.srportto.gestaocomprovantescommand;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Cliente HTTP dos testes de API: chama a aplicação de verdade (servidor real, porta aleatória). */
public final class ClienteApi {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(5)).build();

    private final int porta;

    public ClienteApi(int porta) {
        this.porta = porta;
    }

    /** Resposta já lida: status, cabeçalhos e corpo (texto e JSON). */
    public record Resposta(HttpResponse<String> http) {
        public int status() {
            return http.statusCode();
        }

        public String corpo() {
            return http.body();
        }

        public String cabecalho(String nome) {
            return http.headers().firstValue(nome).orElse("");
        }

        public JsonNode json() {
            return JSON.readTree(http.body());
        }

        public Resposta status(int esperado) {
            assertEquals(esperado, status(), corpo());
            return this;
        }

        /** ETag forte do contrato ("n"); falha se ausente ou fora do formato. */
        public String etag() {
            String etag = cabecalho("ETag");
            org.junit.jupiter.api.Assertions.assertTrue(etag.matches("\"[0-9]+\""), "ETag fora do contrato: " + etag);
            return etag;
        }

        /** Corpo de erro sem detalhe interno: SQL, schema/tabela, constraint, SQLSTATE ou pilha. */
        public Resposta semDetalhesInternos() {
            String texto = corpo().toLowerCase(java.util.Locale.ROOT);
            for (String proibido : List.of("catalogo.", "select ", "insert ", "update ", "constraint", "sqlstate",
                    "psqlexception", "exception", "uk_", "ck_", "trg_", "fn_", "	at ", "hibernate")) {
                org.junit.jupiter.api.Assertions.assertFalse(texto.contains(proibido),
                        "corpo expõe detalhe interno (" + proibido + "): " + corpo());
            }
            return this;
        }

        /** Parâmetros apontados em errors[]. */
        public List<String> parametros() {
            var lista = new java.util.ArrayList<String>();
            json().get("errors").forEach(erro -> lista.add(erro.get("parametro").asString()));
            return lista;
        }

        /** Confere que o corpo cumpre o schema nomeado do openapi.yaml. */
        public Resposta cumpreContrato(String schema) {
            var erros = ContratoOpenApi.validar(schema, corpo());
            assertEquals(List.of(), erros, "corpo fora do contrato " + schema + ": " + corpo());
            return this;
        }
    }

    public Resposta get(String caminho) {
        return enviar("GET", caminho, null, Map.of());
    }

    public Resposta post(String caminho, String corpoJson, Map<String, String> cabecalhos) {
        return enviar("POST", caminho, corpoJson, comTipo(cabecalhos, "application/json"));
    }

    public Resposta put(String caminho, String corpoJson, Map<String, String> cabecalhos) {
        return enviar("PUT", caminho, corpoJson, comTipo(cabecalhos, "application/json"));
    }

    /** PATCH de modelo/template usa JSON Merge Patch (RFC 7396). */
    public Resposta patch(String caminho, String corpoJson, Map<String, String> cabecalhos) {
        return enviar("PATCH", caminho, corpoJson, comTipo(cabecalhos, "application/merge-patch+json"));
    }

    /** Requisição genérica; {@code corpoJson} nulo envia sem corpo. */
    public Resposta enviar(String metodo, String caminho, String corpoJson, Map<String, String> cabecalhos) {
        try {
            var corpo = corpoJson == null
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(corpoJson);
            var req = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + caminho))
                    .timeout(Duration.ofSeconds(30))
                    .method(metodo, corpo);
            cabecalhos.forEach(req::header);
            HttpResponse<String> http = HTTP.send(req.build(), HttpResponse.BodyHandlers.ofString());
            // contrato conferido em toda resposta, sem depender de cada teste lembrar de pedir
            ContratoOpenApi.conferir(metodo, caminho, http.statusCode(), http.headers(), http.body());
            return new Resposta(http);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Falha ao chamar " + metodo + " " + caminho, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrompido ao chamar " + metodo + " " + caminho, e);
        }
    }

    private static Map<String, String> comTipo(Map<String, String> cabecalhos, String tipo) {
        if (cabecalhos.keySet().stream().anyMatch("Content-Type"::equalsIgnoreCase)) {
            return cabecalhos;
        }
        var todos = new java.util.HashMap<>(cabecalhos);
        todos.put("Content-Type", tipo);
        return Map.copyOf(todos);
    }
}
