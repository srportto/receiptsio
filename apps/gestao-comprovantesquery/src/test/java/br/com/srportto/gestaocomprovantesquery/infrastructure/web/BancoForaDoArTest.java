package br.com.srportto.gestaocomprovantesquery.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantesquery.ClienteApi;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * Banco indisponível (porta fechada): a aplicação sobe, responde 503 com Retry-After nas consultas, mantém 400/405
 * (que não precisam do banco) e não vaza detalhe interno.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:1/inexistente",
        "spring.datasource.username=catalogo_leitura",
        "spring.datasource.password=qualquer",
        "spring.datasource.hikari.connection-timeout=500"
})
class BancoForaDoArTest {

    /** Trechos que nunca podem aparecer no corpo de uma resposta de erro. */
    private static final List<String> PROIBIDOS = List.of("jdbc", "postgresql", "localhost", "Connection", "catalogo",
            "SELECT", "Exception", "at br.com", "qualquer");

    /** Id de template bem formado: passa pela validação e cai no banco (que está fora do ar). */
    private static final String ID_TEMPLATE = "0190a1b2-0000-7000-8000-000000000011";

    @LocalServerPort
    int porta;

    ClienteApi api;

    @BeforeEach
    void iniciar() {
        api = new ClienteApi(porta);
    }

    private static void semVazamento(String corpo) {
        for (String trecho : PROIBIDOS) {
            assertFalse(corpo.contains(trecho), "o corpo vazou '" + trecho + "': " + corpo);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"/modelos", "/campos", "/templates-estruturais", "/templates-variaveis", "/comprovantes"})
    @DisplayName("Listagens com banco fora do ar: 503, Retry-After e Problem Details sem detalhe interno")
    void listagemIndisponivel(String caminho) {
        long inicio = System.nanoTime();
        var resposta = api.get(caminho).status(503).cumpreContrato("ProblemDetails");
        long ms = (System.nanoTime() - inicio) / 1_000_000;

        assertTrue(resposta.cabecalho("Content-Type").startsWith("application/problem+json"));
        assertEquals("5", resposta.cabecalho("Retry-After"));
        assertEquals("Serviço indisponível", resposta.json().get("title").asString());
        semVazamento(resposta.corpo());
        assertTrue(ms < 5_000, "deveria falhar em até connection-timeout + folga, levou " + ms + " ms");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/modelos/COMPPIX/versoes/2", "/templates-estruturais/" + ID_TEMPLATE,
            "/templates-variaveis/" + ID_TEMPLATE})
    @DisplayName("Detalhes com banco fora do ar: também 503, com Retry-After e sem vazamento")
    void detalheIndisponivel(String caminho) {
        var resposta = api.get(caminho).status(503).cumpreContrato("ProblemDetails");
        assertEquals("5", resposta.cabecalho("Retry-After"));
        semVazamento(resposta.corpo());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/modelos?situacao=XYZ", "/modelos?size=500", "/modelos/comppix/versoes/0",
            "/campos?tipoDado=MOEDA", "/templates-estruturais/abc", "/comprovantes?size=0",
            "/comprovantes?parametroDesconhecido=1"})
    @DisplayName("Parâmetros inválidos dão 400 mesmo sem banco: a validação vem antes de qualquer consulta")
    void validacaoAntesDoBanco(String caminho) {
        api.get(caminho).status(400).cumpreContrato("ProblemDetails");
    }

    @Test
    @DisplayName("Escrita continua 405 sem banco")
    void escritaSemBanco() {
        api.enviar("POST", "/modelos").status(405).cumpreContrato("ProblemDetails");
    }

    @Test
    @DisplayName("A aplicação segue viva: /disponibilidade, liveness e readiness 200; o banco aparece só em /dependencias")
    void aplicacaoViva() {
        api.get("/disponibilidade").status(200);
        api.get("/actuator/health/liveness").status(200);
        api.get("/actuator/health/readiness").status(200);
        api.get("/actuator/health/dependencias").status(503);
    }
}
