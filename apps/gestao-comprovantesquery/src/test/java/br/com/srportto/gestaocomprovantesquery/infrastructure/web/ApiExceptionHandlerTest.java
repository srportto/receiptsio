package br.com.srportto.gestaocomprovantesquery.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import org.apache.catalina.connector.ClientAbortException;
import org.apache.tomcat.util.http.InvalidParameterException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;

/** Handler central sem servidor: o que vai para o log e quando não há corpo a escrever. */
@ExtendWith(OutputCaptureExtension.class)
class ApiExceptionHandlerTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    @DisplayName("Cliente desconectado (ClientAbortException, AsyncRequestNotUsableException): sem corpo e sem ERROR")
    void clienteDesconectado(CapturedOutput saida) {
        assertNull(handler.inesperado(new ClientAbortException(new IOException("Broken pipe"))));
        assertNull(handler.inesperado(new AsyncRequestNotUsableException("Response not usable after response errors.")));
        assertFalse(saida.getAll().contains("ERROR"), saida.getAll());
        assertFalse(saida.getAll().contains("Falha inesperada"), saida.getAll());
    }

    @Test
    @DisplayName("Codificação inválida na query: 400 com o detalhe de UTF-8, sem ERROR no log")
    void codificacaoInvalida(CapturedOutput saida) {
        var resposta = handler.parametrosIlegiveis(new InvalidParameterException("falha de decodificação",
                new CharacterCodingException()));
        assertEquals(400, resposta.getStatus());
        assertEquals("A codificação dos parâmetros de consulta é inválida (esperado UTF-8).", resposta.getDetail());
        assertFalse(saida.getAll().contains("ERROR"), saida.getAll());
    }

    @Test
    @DisplayName("Outra recusa do container (ex.: excesso de parâmetros): 400 com detalhe genérico, sem falar em UTF-8")
    void outraRecusaDoContainer(CapturedOutput saida) {
        var resposta = handler.parametrosIlegiveis(new InvalidParameterException("More than the maximum number"));
        assertEquals(400, resposta.getStatus());
        assertEquals("Os parâmetros da requisição não puderam ser lidos.", resposta.getDetail());
        assertFalse(saida.getAll().contains("ERROR"), saida.getAll());
    }

    @Test
    @DisplayName("Falha inesperada: 500 com log ERROR citando a causa mais específica")
    void falhaInesperada(CapturedOutput saida) {
        var resposta = handler.inesperado(new IllegalStateException("embrulho", new IOException("causa-raiz-xyz")));
        assertNotNull(resposta);
        assertEquals(500, resposta.getStatusCode().value());
        assertTrue(saida.getAll().contains("ERROR"), saida.getAll());
        assertTrue(saida.getAll().contains("causa-raiz-xyz"), saida.getAll());
    }
}
