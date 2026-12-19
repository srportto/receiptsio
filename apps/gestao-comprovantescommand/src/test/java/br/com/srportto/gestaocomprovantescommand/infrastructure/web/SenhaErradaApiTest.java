package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import br.com.srportto.gestaocomprovantescommand.BancoDeTeste;
import br.com.srportto.gestaocomprovantescommand.ClienteApi;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Credencial recusada (SQLSTATE classe 28) é erro de configuração, não indisponibilidade: 500 genérico (com ERROR no
 * log), nunca 503 com Retry-After, que faria o cliente repetir à toa. Cobre a consulta de campo e a emissão de
 * comprovante (as duas rotas novas).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SenhaErradaApiTest {

    @DynamicPropertySource
    static void senhaErrada(DynamicPropertyRegistry registro) {
        BancoDeTeste.registrar(registro);
        registro.add("DB_CATALOGO_ESCRITA_PASSWORD", () -> "senha-errada");
    }

    @LocalServerPort
    int porta;

    @Test
    @DisplayName("Senha da role recusada pelo banco: 500 sem detalhe e sem Retry-After")
    void senhaRecusada() {
        var resposta = new ClienteApi(porta).get("/campos/1").status(500).cumpreContrato("ProblemDetails")
                .semDetalhesInternos();
        org.junit.jupiter.api.Assertions.assertEquals("", resposta.cabecalho("Retry-After"));
    }

    @Test
    @DisplayName("Emissão de comprovante com senha da role recusada: 500 sem detalhe e sem Retry-After")
    void senhaRecusadaNaEmissao() {
        // mesmo corpo válido da emissão: a falha acontece ao abrir a transação, não na validação prévia
        String corpo = "{\"idModelo\":\"COMPPIX\",\"versao\":2,"
                + "\"valores\":{\"id_transacao\":\"019ac9a0-7b1e-7c3d-9f00-0000000000e1\"}}";
        var resposta = new ClienteApi(porta).post("/comprovantes", corpo,
                java.util.Map.of("Idempotency-Key", "comprovante-senha-errada")).status(500)
                .cumpreContrato("ProblemDetails").semDetalhesInternos();
        org.junit.jupiter.api.Assertions.assertEquals("", resposta.cabecalho("Retry-After"));
    }
}
