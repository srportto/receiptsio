package br.com.srportto.gestaocomprovantesquery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Spike do teste de contrato: prova que o validador entende o OpenAPI 3.1 do contrato, aceita corpo válido
 * (inclusive tipo {@code ["integer","null"]}) e rejeita corpo inválido pelo motivo certo.
 */
class ContratoOpenApiTest {

    private static final String RESUMO = "{\"idModelo\":\"COMPPIX\",\"versao\":2,\"descricao\":\"PIX\","
            + "\"situacao\":\"ATIVO\",\"dataHoraAtualizacao\":\"2026-11-22T15:00:00-03:00\"}";

    private static String pagina(String resumo) {
        return "{\"items\":[" + resumo + "],\"pagination\":{\"page\":1,\"size\":20,\"totalElements\":1,\"totalPages\":1}}";
    }

    @Test
    @DisplayName("Corpo válido de PaginaModelos passa")
    void paginaValida() {
        assertEquals(List.of(), ContratoOpenApi.validar("PaginaModelos", pagina(RESUMO)));
    }

    @Test
    @DisplayName("Página vazia também cumpre o contrato")
    void paginaVazia() {
        var corpo = "{\"items\":[],\"pagination\":{\"page\":1,\"size\":20,\"totalElements\":0,\"totalPages\":0}}";
        assertEquals(List.of(), ContratoOpenApi.validar("PaginaModelos", corpo));
    }

    @Test
    @DisplayName("Campo obrigatório faltando é rejeitado")
    void campoFaltando() {
        var semSituacao = RESUMO.replace("\"situacao\":\"ATIVO\",", "");
        var erros = ContratoOpenApi.validar("PaginaModelos", pagina(semSituacao));
        assertFalse(erros.isEmpty());
        assertTrue(erros.stream().anyMatch(e -> e.contains("situacao")), erros.toString());
    }

    @Test
    @DisplayName("situacao fora do enum é rejeitada")
    void enumInvalido() {
        var erros = ContratoOpenApi.validar("PaginaModelos", pagina(RESUMO.replace("ATIVO", "XYZ")));
        assertFalse(erros.isEmpty());
    }

    @Test
    @DisplayName("Tipo errado é rejeitado (versao como texto)")
    void tipoErrado() {
        var erros = ContratoOpenApi.validar("PaginaModelos", pagina(RESUMO.replace("\"versao\":2", "\"versao\":\"2\"")));
        assertFalse(erros.isEmpty());
    }

    @Test
    @DisplayName("Campo estrutural aceita posicaoIndexador nulo (tipo [integer, null]) e rejeita texto")
    void tipoNuloOpenApi31() {
        var campo = "{\"idCampo\":1,\"nomeCampo\":\"valor\",\"tipoDado\":\"DECIMAL\",\"ordem\":1,"
                + "\"aceitaNuloVazio\":false,\"posicaoIndexador\":%s,\"descricaoCampoTemplate\":null,"
                + "\"descricaoBase\":\"Valor\",\"descricaoEfetiva\":\"Valor\"}";
        assertEquals(List.of(), ContratoOpenApi.validar("CampoEstrutural", campo.formatted("null")));
        assertEquals(List.of(), ContratoOpenApi.validar("CampoEstrutural", campo.formatted("3")));
        assertFalse(ContratoOpenApi.validar("CampoEstrutural", campo.formatted("\"x\"")).isEmpty());
    }

    @Test
    @DisplayName("format é verificado: date-time inválido e uuid inválido são rejeitados")
    void formatoVerificado() {
        var dataInvalida = RESUMO.replace("2026-11-22T15:00:00-03:00", "22/11/2026 15:00");
        var erros = ContratoOpenApi.validar("PaginaModelos", pagina(dataInvalida));
        assertTrue(erros.stream().anyMatch(e -> e.contains("date-time")), erros.toString());

        var template = "{\"idTemplate\":\"%s\",\"nome\":\"x\",\"situacao\":\"RASCUNHO\",\"campos\":[]}";
        assertEquals(List.of(), ContratoOpenApi.validar("TemplateVariavel",
                template.formatted("0190a1b2-0000-7000-8000-000000000002")));
        assertFalse(ContratoOpenApi.validar("TemplateVariavel", template.formatted("nao-e-uuid")).isEmpty());
    }

    @Test
    @DisplayName("Template nulo é aceito (rascunho sem partes); presente exige situacao do domínio")
    void templateNuloOuComSituacao() {
        assertEquals(List.of(), ContratoOpenApi.validar("TemplateEstrutural", "null"));
        assertEquals(List.of(), ContratoOpenApi.validar("TemplateVariavel", "null"));
        var semSituacao = "{\"idTemplate\":\"0190a1b2-0000-7000-8000-000000000002\",\"nome\":\"x\",\"campos\":[]}";
        assertFalse(ContratoOpenApi.validar("TemplateVariavel", semSituacao).isEmpty());
        var situacaoInvalida = semSituacao.replace("\"campos\"", "\"situacao\":\"ATIVO\",\"campos\"");
        assertFalse(ContratoOpenApi.validar("TemplateVariavel", situacaoInvalida).isEmpty());
    }

    @Test
    @DisplayName("ProblemDetails com errors[] cumpre o contrato; sem status é rejeitado")
    void problemDetails() {
        var valido = "{\"type\":\"about:blank\",\"title\":\"Requisição inválida\",\"status\":400,"
                + "\"errors\":[{\"parametro\":\"size\",\"mensagem\":\"deve ser um inteiro de 1 a 100\"}]}";
        assertEquals(List.of(), ContratoOpenApi.validar("ProblemDetails", valido));
        assertFalse(ContratoOpenApi.validar("ProblemDetails", "{\"type\":\"about:blank\",\"title\":\"x\"}").isEmpty());
    }

    private static final String COMPROVANTE = "{\"idComprovante\":\"019ac9a0-8c2f-7a1b-9d4e-2f6a1b3c5d70\","
            + "\"idModelo\":\"COMPPIX\",\"versao\":2,"
            + "\"indexadores\":{\"1\":\"019ac9a0-7b1e-7c3d-9f00-0000000000e1\"},"
            + "\"valores\":{\"id_transacao\":\"019ac9a0-7b1e-7c3d-9f00-0000000000e1\",\"valor\":\"150.00\"},"
            + "\"dataHoraEmissao\":\"2026-12-19T14:30:05-03:00\"}";

    @Test
    @DisplayName("Página de comprovantes passa; página vazia (filtro sem correspondência) também cumpre")
    void paginaComprovantes() {
        assertEquals(List.of(), ContratoOpenApi.validar("PaginaComprovantes", pagina(COMPROVANTE)));
        var vazia = "{\"items\":[],\"pagination\":{\"page\":2,\"size\":20,\"totalElements\":0,\"totalPages\":0}}";
        assertEquals(List.of(), ContratoOpenApi.validar("PaginaComprovantes", vazia));
    }

    @Test
    @DisplayName("ComprovanteResumo exige campos obrigatórios e valor de indexador em texto")
    void comprovanteResumoEstrito() {
        // Campo obrigatório faltando é rejeitado, como nas demais listagens
        assertFalse(ContratoOpenApi.validar("ComprovanteResumo",
                COMPROVANTE.replace("\"versao\":2,", "")).isEmpty());
        // Valor de indexador é texto: inteiro não passa na igualdade estrita
        assertFalse(ContratoOpenApi.validar("ComprovanteResumo",
                COMPROVANTE.replace("\"1\":\"019ac9a0-7b1e-7c3d-9f00-0000000000e1\"", "\"1\":1")).isEmpty());
        // dataHoraEmissao é verificado como date-time (format ativo no validador)
        var erros = ContratoOpenApi.validar("ComprovanteResumo",
                COMPROVANTE.replace("2026-12-19T14:30:05-03:00", "19/12/2026"));
        assertTrue(erros.stream().anyMatch(e -> e.contains("date-time")), erros.toString());
    }
}
