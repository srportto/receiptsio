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

    @Test
    @DisplayName("ComprovanteEmissao exige idModelo, versao e valores; propriedade desconhecida é recusada")
    void comprovanteEmissaoEstrita() {
        String valido = "{\"idModelo\":\"COMPPIX\",\"versao\":2,"
                + "\"valores\":{\"id_transacao\":\"019ac9a0-7b1e-7c3d-9f00-0000000000e1\",\"valor\":\"150.00\"}}";
        assertEquals(List.of(), ContratoOpenApi.validar("ComprovanteEmissao", valido));
        // Propriedade fora do contrato (entrada estrita) é recusada, inclusive em snake_case
        assertFalse(ContratoOpenApi.validar("ComprovanteEmissao",
                "{\"idModelo\":\"COMPPIX\",\"versao\":2,\"valores\":{},\"id_modelo\":\"COMPPIX\"}").isEmpty());
        assertFalse(ContratoOpenApi.validar("ComprovanteEmissao",
                "{\"idModelo\":\"COMPPIX\",\"versao\":2}").isEmpty());
    }

    @Test
    @DisplayName("IndexadoresComprovante aceita posições 1 a 5 com texto; posição 6, número e vazio falham")
    void indexadoresComprovante() {
        assertEquals(List.of(), ContratoOpenApi.validar("IndexadoresComprovante",
                "{\"1\":\"019ac9a0-7b1e-7c3d-9f00-0000000000e1\",\"2\":\"contato@exemplo.com.br\"}"));
        // Valor de indexador é texto: inteiro não passa
        assertFalse(ContratoOpenApi.validar("IndexadoresComprovante", "{\"1\":1}").isEmpty());
        // Indexador vazio não é emitido (a consulta compara por igualdade estrita de texto)
        assertFalse(ContratoOpenApi.validar("IndexadoresComprovante", "{\"1\":\"\"}").isEmpty());
        // Posição fora de 1 a 5 não existe no template estrutural
        assertFalse(ContratoOpenApi.validar("IndexadoresComprovante", "{\"6\":\"x\"}").isEmpty());
    }

    @Test
    @DisplayName("ComprovanteEmitido exige todos os campos persistidos; dataHoraEmissao é date-time")
    void comprovanteEmitido() {
        String valido = "{\"idComprovante\":\"019ac9a0-8c2f-7a1b-9d4e-2f6a1b3c5d70\",\"idModelo\":\"COMPPIX\","
                + "\"versao\":2,\"valores\":{\"valor\":\"150.00\"},"
                + "\"indexadores\":{\"1\":\"019ac9a0-7b1e-7c3d-9f00-0000000000e1\"},"
                + "\"dataHoraEmissao\":\"2026-12-19T14:30:05-03:00\"}";
        assertEquals(List.of(), ContratoOpenApi.validar("ComprovanteEmitido", valido));
        // Ausência de indexadores é recusada (todo emitido tem ao menos a posição 1)
        assertFalse(ContratoOpenApi.validar("ComprovanteEmitido", valido
                .replace(",\"indexadores\":{\"1\":\"019ac9a0-7b1e-7c3d-9f00-0000000000e1\"}", "")).isEmpty());
        // dataHoraEmissao fora de ISO 8601 falha (format verificável)
        assertFalse(ContratoOpenApi.validar("ComprovanteEmitido",
                valido.replace("2026-12-19T14:30:05-03:00", "19/12/2026 14:30")).isEmpty());
    }
}
