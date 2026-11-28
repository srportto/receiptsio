package br.com.srportto.gestaocomprovantescommand;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** O validador lê o contrato da command e distingue corpo conforme de corpo fora do schema (sem Docker). */
class ContratoOpenApiTest {

    @Test
    @DisplayName("Problem Details conforme passa; status fora de 400..599 e title ausente falham")
    void validaProblemDetails() {
        assertEquals(List.of(), ContratoOpenApi.validar("ProblemDetails",
                "{\"type\":\"about:blank\",\"title\":\"Requisição inválida\",\"status\":400,"
                        + "\"errors\":[{\"parametro\":\"idModelo\",\"mensagem\":\"inválido\"}]}"));
        assertFalse(ContratoOpenApi.validar("ProblemDetails", "{\"status\":200}").isEmpty());
    }

    @Test
    @DisplayName("Schema com $ref interno resolve: Campo com tipoDado fora do enum falha")
    void resolveReferenciasInternas() {
        assertFalse(ContratoOpenApi.validar("Campo",
                "{\"idCampo\":1,\"nomeCampo\":\"valor\",\"tipoDado\":\"INEXISTENTE\",\"descricao\":\"x\"}").isEmpty());
    }
}
