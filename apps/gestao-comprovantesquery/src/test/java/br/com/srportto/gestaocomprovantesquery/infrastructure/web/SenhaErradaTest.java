package br.com.srportto.gestaocomprovantesquery.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantesquery.BancoDeTeste;
import br.com.srportto.gestaocomprovantesquery.ClienteApi;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Banco no ar, mas recusando a credencial (SQLSTATE 28P01): é erro de configuração, não indisponibilidade.
 * Responde 500 genérico (sem Retry-After, porque repetir não resolve) e registra ERROR com o SQLSTATE.
 * Coberto para as rotas existentes e para a nova GET /comprovantes (tarefa 7.4).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.hikari.connection-timeout=1000"
})
@ExtendWith(OutputCaptureExtension.class)
class SenhaErradaTest {

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registro) {
        BancoDeTeste.registrar(registro);
        registro.add("spring.datasource.password", () -> "senha_errada_teste");
    }

    @LocalServerPort
    int porta;

    @ParameterizedTest(name = "GET {0}: credencial recusada")
    @ValueSource(strings = {"/modelos", "/comprovantes"})
    @DisplayName("Credencial recusada: 500 sem Retry-After, log ERROR com SQLSTATE 28P01 e sem a senha")
    void credencialRecusada(String caminho, CapturedOutput saida) {
        var resposta = new ClienteApi(porta).get(caminho).status(500).cumpreContrato("ProblemDetails");
        assertEquals("Erro interno", resposta.json().get("title").asString());
        assertEquals("", resposta.cabecalho("Retry-After"));
        assertFalse(resposta.corpo().contains("28P01"), resposta.corpo());

        assertTrue(saida.getAll().contains("\"level\":\"ERROR\""), saida.getAll());
        assertTrue(saida.getAll().contains("28P01"), saida.getAll());
        assertFalse(saida.getAll().contains("senha_errada_teste"), "a senha não pode ir para o log");
    }
}
