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
 * log), nunca 503 com Retry-After, que faria o cliente repetir à toa.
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
}
