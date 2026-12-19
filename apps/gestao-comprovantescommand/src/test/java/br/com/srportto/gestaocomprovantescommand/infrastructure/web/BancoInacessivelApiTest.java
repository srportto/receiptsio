package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.ClienteApi;
import java.io.IOException;
import java.net.ServerSocket;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Banco fora do ar (conexão recusada): 503 com Retry-After, não 500. Sem contêiner: porta local fechada.
 * Cobre a criação de template e a emissão de comprovante (as duas rotas novas).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BancoInacessivelApiTest {

    @DynamicPropertySource
    static void bancoFechado(DynamicPropertyRegistry registro) throws IOException {
        int portaFechada;
        try (var socket = new ServerSocket(0)) {
            portaFechada = socket.getLocalPort();
        }
        registro.add("DB_HOST", () -> "localhost");
        registro.add("DB_PORT", () -> portaFechada);
        registro.add("DB_NAME", () -> "inexistente");
        registro.add("DB_CATALOGO_ESCRITA_PASSWORD", () -> "qualquer");
    }

    @LocalServerPort
    int porta;

    @Test
    @DisplayName("Criar template com o banco parado: 503 com Retry-After, sem detalhe interno")
    void bancoParado() {
        var resposta = new ClienteApi(porta).post("/templates-estruturais", "{\"nome\":\"x\"}",
                java.util.Map.of("Idempotency-Key", "banco-parado")).status(503).cumpreContrato("ProblemDetails")
                .semDetalhesInternos();
        assertTrue(resposta.cabecalho("Retry-After").matches("[1-9][0-9]*"));
    }

    @Test
    @DisplayName("Emitir comprovante com o banco parado: 503 com Retry-After, sem detalhe interno")
    void comprovanteComBancoParado() {
        // corpo e chave válidos até a validação pré-transação (idModelo, versao e formato de valores);
        // a conferência dos valores contra o modelo só roda dentro da transação, que nem chega a abrir
        String corpo = "{\"idModelo\":\"COMPPIX\",\"versao\":2,"
                + "\"valores\":{\"id_transacao\":\"019ac9a0-7b1e-7c3d-9f00-0000000000e1\"}}";
        var resposta = new ClienteApi(porta).post("/comprovantes", corpo,
                java.util.Map.of("Idempotency-Key", "comprovante-banco-parado")).status(503)
                .cumpreContrato("ProblemDetails").semDetalhesInternos();
        assertTrue(resposta.cabecalho("Retry-After").matches("[1-9][0-9]*"));
    }
}
