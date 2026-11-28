package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.com.srportto.gestaocomprovantescommand.BancoDeTeste;
import br.com.srportto.gestaocomprovantescommand.ClienteApi;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Borda de entrada com a configuração real (sem sobrescrever propriedades): Jackson estrito (D7) e corpo máximo de
 * 64 KB (D8). Ainda não há POST de negócio; um controller de eco só dos testes lê o corpo.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(EntradaEstritaTest.EcoController.class)
class EntradaEstritaTest {

    /** Corpo com os tipos que o contrato usa: texto, inteiro, booleano e enum. */
    record Eco(String nome, int ordem, boolean aceitaNuloVazio, Tipo tipo) {
    }

    enum Tipo { TEXTO, DECIMAL }

    @RestController
    static class EcoController {
        @PostMapping("/eco")
        Eco eco(@RequestBody Eco corpo) {
            return corpo;
        }

        /** Falha não prevista, com texto interno que nunca pode chegar ao cliente. */
        @org.springframework.web.bind.annotation.GetMapping("/explode")
        Eco explode() {
            throw new IllegalStateException("falha interna: SELECT * FROM catalogo.campo");
        }
    }

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registro) {
        BancoDeTeste.registrar(registro);
    }

    @LocalServerPort
    int porta;

    ClienteApi api;

    @BeforeEach
    void iniciar() {
        api = new ClienteApi(porta);
    }

    @Test
    @DisplayName("Corpo conforme chega ao controller")
    void corpoConforme() {
        var json = api.post("/eco", "{\"nome\":\"a\",\"ordem\":1,\"aceitaNuloVazio\":true,\"tipo\":\"TEXTO\"}",
                Map.of()).status(200).json();
        assertEquals(1, json.get("ordem").asInt());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
            // propriedade desconhecida (como situacao no corpo)
            "{\"nome\":\"a\",\"ordem\":1,\"aceitaNuloVazio\":true,\"tipo\":\"TEXTO\",\"situacao\":\"ATIVO\"}",
            // texto não vira número
            "{\"nome\":\"a\",\"ordem\":\"1\",\"aceitaNuloVazio\":true,\"tipo\":\"TEXTO\"}",
            // fração não vira inteiro
            "{\"nome\":\"a\",\"ordem\":1.5,\"aceitaNuloVazio\":true,\"tipo\":\"TEXTO\"}",
            // número não vira booleano nem texto
            "{\"nome\":\"a\",\"ordem\":1,\"aceitaNuloVazio\":1,\"tipo\":\"TEXTO\"}",
            "{\"nome\":5,\"ordem\":1,\"aceitaNuloVazio\":true,\"tipo\":\"TEXTO\"}",
            // número não vira enum
            "{\"nome\":\"a\",\"ordem\":1,\"aceitaNuloVazio\":true,\"tipo\":0}",
            // null não vira primitivo
            "{\"nome\":\"a\",\"ordem\":null,\"aceitaNuloVazio\":true,\"tipo\":\"TEXTO\"}",
            // chave repetida
            "{\"nome\":\"a\",\"nome\":\"b\",\"ordem\":1,\"aceitaNuloVazio\":true,\"tipo\":\"TEXTO\"}",
            // conteúdo depois do objeto raiz
            "{\"nome\":\"a\",\"ordem\":1,\"aceitaNuloVazio\":true,\"tipo\":\"TEXTO\"} {}"
    })
    @DisplayName("Entrada fora do formato estrito é recusada com 400 em Problem Details")
    void entradaFrouxaRecusada(String corpo) {
        var resposta = api.post("/eco", corpo, Map.of()).status(400).cumpreContrato("ProblemDetails");
        assertEquals("application/problem+json", resposta.cabecalho("Content-Type"));
    }

    @Test
    @DisplayName("Corpo acima de 64 KB com Content-Length: 413 em Problem Details")
    void corpoGrandeComContentLength() {
        api.post("/eco", corpoDeTamanho(65 * 1024), Map.of()).status(413).cumpreContrato("ProblemDetails");
    }

    @Test
    @DisplayName("Corpo acima de 64 KB sem Content-Length (chunked): 413 na leitura")
    void corpoGrandeChunked() throws Exception {
        byte[] bytes = corpoDeTamanho(65 * 1024).getBytes(StandardCharsets.UTF_8);
        var req = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + "/eco"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(bytes)))
                .build();
        var resposta = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()
                .send(req, HttpResponse.BodyHandlers.ofString());
        assertEquals(413, resposta.statusCode(), resposta.body());
    }

    @Test
    @DisplayName("Corpo logo abaixo de 64 KB é aceito")
    void corpoNoLimite() {
        api.post("/eco", corpoDeTamanho(64 * 1024 - 100), Map.of()).status(200);
    }

    @Test
    @DisplayName("Erro não mapeado: 500 genérico, sem detalhe interno (fica só no log)")
    void erroInesperado() {
        var resposta = api.get("/explode").status(500).cumpreContrato("ProblemDetails").semDetalhesInternos();
        assertEquals("Erro interno", resposta.json().get("title").asString());
    }

    /** JSON válido com o tamanho aproximado pedido (o texto do nome preenche). */
    private static String corpoDeTamanho(int bytes) {
        String moldura = "{\"nome\":\"\",\"ordem\":1,\"aceitaNuloVazio\":true,\"tipo\":\"TEXTO\"}";
        return moldura.replace("\"nome\":\"\"", "\"nome\":\"" + "a".repeat(bytes - moldura.length()) + "\"");
    }
}
