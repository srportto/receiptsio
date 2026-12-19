package br.com.srportto.gestaocomprovantesquery.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantesquery.BancoDeTeste;
import br.com.srportto.gestaocomprovantesquery.ClienteApi;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;

/**
 * API de ponta a ponta do GET /comprovantes: servidor real, PostgreSQL real com a role de leitura. Toda resposta,
 * de sucesso ou de erro, também é validada contra os schemas de {@code docs/contratos-rest/.../openapi.yaml}.
 *
 * <p>Seed (o mesmo do {@code ComprovantesJdbcTest}): 7 comprovantes com ids terminando em 01 a 07. Ordem fixa
 * sem filtro: 03, 01, 02, 05, 04, 07, 06 (emissão DESC com desempate por id DESC — 05 e 04 empatam às 12:00;
 * 07 e 06 empatam às 11:00). Os cenários seguem a spec {@code consulta-comprovantes}: listagem com filtros,
 * paginação por offset, entrada estrita e itens autocontidos.
 */
/**
 * Pool menor que o de produção (10) de propósito: cada contexto de teste mantém o seu pool de conexões vivo no
 * contêiner compartilhado, e a suíte inteira já fica perto do max_connections do PostgreSQL. Os testes são
 * sequenciais (uma requisição por vez), então 2 conexões bastam com folga.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.hikari.maximum-pool-size=2"})
class ComprovantesApiTest {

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

    @BeforeAll
    static void semear() throws SQLException {
        try (var conexao = BancoDeTeste.conexaoAdmin();
                var st = conexao.createStatement()) {
            // apaga antes de semear: se uma execução anterior caiu no meio, o seed não duplica
            st.execute("DELETE FROM comprovantes.comprovante");
            st.execute("""
                    INSERT INTO comprovantes.comprovante
                      (id_comprovante, id_modelo, versao, valores, indexadores, data_hora_emissao)
                    VALUES
                      ('aaaaaaaa-0000-0000-0000-000000000001', 'COMPPIX', 2,
                       '{"valor": "150.00", "numero_lote": 7, "data_hora_transacao": "2026-12-19T14:30:00-03:00", "confirmado": true}'::jsonb,
                       '{"1": "PIX-A1", "2": "contato@a.com"}'::jsonb,
                       '2026-12-19T14:30:05-03'),
                      ('aaaaaaaa-0000-0000-0000-000000000002', 'COMPPIX', 2,
                       '{"valor": "80.00"}'::jsonb,
                       '{"1": "PIX-B2", "2": "contato@b.com"}'::jsonb,
                       '2026-12-19T13:00:00-03'),
                      ('aaaaaaaa-0000-0000-0000-000000000003', 'COMPTED', 1,
                       '{"valor": "2500.00", "tipo_pagamento": "TED"}'::jsonb,
                       '{"1": "TED-C3"}'::jsonb,
                       '2026-12-19T15:00:00-03'),
                      ('aaaaaaaa-0000-0000-0000-000000000004', 'COMPPIX', 2,
                       '{"valor": "12.00"}'::jsonb,
                       '{"1": "PIX-E4", "2": "empate@x.com"}'::jsonb,
                       '2026-12-19T12:00:00-03'),
                      ('aaaaaaaa-0000-0000-0000-000000000005', 'COMPPIX', 2,
                       '{"valor": "10.00", "anotacao": null}'::jsonb,
                       '{"1": "PIX-E5", "2": "empate@x.com"}'::jsonb,
                       '2026-12-19T12:00:00-03'),
                      ('aaaaaaaa-0000-0000-0000-000000000006', 'COMPPIX', 2,
                       '{"valor": "5.00"}'::jsonb,
                       '{"1": "pix-case", "2": "caixa@x.com"}'::jsonb,
                       '2026-12-19T11:00:00-03'),
                      ('aaaaaaaa-0000-0000-0000-000000000007', 'COMPPIX', 2,
                       '{"valor": "6.00"}'::jsonb,
                       '{"1": "PIX-CASE", "2": "caixa@x.com"}'::jsonb,
                       '2026-12-19T11:00:00-03')
                    """);
        }
    }

    @AfterAll
    static void limpar() throws SQLException {
        try (var conexao = BancoDeTeste.conexaoAdmin();
                var st = conexao.createStatement()) {
            st.execute("DELETE FROM comprovantes.comprovante");
        }
    }

    /** Últimos dois caracteres do id de cada item (o seed usa ids 01 a 07 para conferir a ordem). */
    private static List<String> sufixos(JsonNode pagina) {
        var sufixos = new ArrayList<String>();
        for (JsonNode item : pagina.get("items")) {
            sufixos.add(item.get("idComprovante").asString().substring(34));
        }
        return sufixos;
    }

    private static List<String> parametrosComErro(JsonNode problema) {
        var nomes = new ArrayList<String>();
        for (JsonNode erro : problema.get("errors")) {
            nomes.add(erro.get("parametro").asString());
        }
        return nomes;
    }

    private static String mensagemDe(JsonNode problema, String parametro) {
        for (JsonNode erro : problema.get("errors")) {
            if (erro.get("parametro").asString().equals(parametro)) {
                return erro.get("mensagem").asString();
            }
        }
        throw new AssertionError("nenhum erro citou o parâmetro " + parametro + ": " + problema);
    }

    // --------------------------------------------------------------- listagem

    @Test
    @DisplayName("GET /comprovantes sem filtro: 200, os 7 comprovantes na ordem fixa e pagination com os padrões")
    void listarSemFiltro() {
        var resposta = api.get("/comprovantes").status(200).cumpreContrato("PaginaComprovantes");
        assertTrue(resposta.cabecalho("Content-Type").startsWith("application/json"));
        // ordem fixa: emissão DESC com desempate por id DESC (05 antes de 04; 07 antes de 06)
        assertEquals(List.of("03", "01", "02", "05", "04", "07", "06"), sufixos(resposta.json()));
        var pagination = resposta.json().get("pagination");
        assertEquals(1, pagination.get("page").asInt());
        assertEquals(20, pagination.get("size").asInt());
        assertEquals(7, pagination.get("totalElements").asInt());
        assertEquals(1, pagination.get("totalPages").asInt());
    }

    @Test
    @DisplayName("Item autocontido: id, modelo, versão, indexadores por posição, valores na forma da emissão (Q1)")
    void itemAutocontido() {
        var item = api.get("/comprovantes?indexador1=PIX-A1").status(200).json().get("items").get(0);
        assertEquals("aaaaaaaa-0000-0000-0000-000000000001", item.get("idComprovante").asString());
        assertEquals("COMPPIX", item.get("idModelo").asString());
        assertEquals(2, item.get("versao").asInt());
        // indexadores: objeto com as posições presentes como chaves "1" a "5" e valores em texto
        assertEquals("PIX-A1", item.get("indexadores").get("1").asString());
        assertEquals("contato@a.com", item.get("indexadores").get("2").asString());
        // Q1: DECIMAL/TEXTO/UUID -> string; INTEIRO -> inteiro JSON; DATA_HORA -> texto ISO; BOOLEANO -> booleano
        var valores = item.get("valores");
        assertEquals("150.00", valores.get("valor").asString());
        assertTrue(valores.get("numero_lote").isIntegralNumber());
        assertEquals(7, valores.get("numero_lote").asInt());
        assertEquals("2026-12-19T14:30:00-03:00", valores.get("data_hora_transacao").asString());
        assertTrue(valores.get("confirmado").isBoolean());
        assertTrue(valores.get("confirmado").booleanValue());
        assertTrue(item.get("dataHoraEmissao").asString().matches("\\d{4}-\\d{2}-\\d{2}T.*"));
    }

    @Test
    @DisplayName("Valor nulo do jsonb sobrevive como null no item (a chave continua presente)")
    void valorNuloPreservado() {
        var item = api.get("/comprovantes?indexador1=PIX-E5").status(200).json().get("items").get(0);
        assertTrue(item.get("valores").has("anotacao"));
        assertTrue(item.get("valores").get("anotacao").isNull());
    }

    @Test
    @DisplayName("Filtro único por posição de indexador (indexador 2)")
    void filtroUnico() {
        var corpo = api.get("/comprovantes?indexador2=contato@b.com").status(200)
                .cumpreContrato("PaginaComprovantes").json();
        assertEquals(List.of("02"), sufixos(corpo));
        assertEquals(1, corpo.get("pagination").get("totalElements").asInt());
    }

    @Test
    @DisplayName("Filtros combinados por E; posição sem filtro não restringe")
    void combinadosPorE() {
        // indexador 1 e 2 juntos: só o 05 casa os dois
        assertEquals(List.of("05"), sufixos(api.get("/comprovantes?indexador1=PIX-E5&indexador2=empate@x.com")
                .status(200).json()));
        // valores incompatíveis entre si: nada casa
        assertTrue(api.get("/comprovantes?indexador1=PIX-E5&indexador2=contato@a.com").status(200)
                .json().get("items").isEmpty());
        // indexador 3 ausente não restringe: o filtro só na posição 1 devolve o mesmo que filtro único
        assertEquals(List.of("03"), sufixos(api.get("/comprovantes?indexador1=TED-C3").status(200).json()));
    }

    @Test
    @DisplayName("Sem correspondência: 200 com items vazio, totalElements 0 e totalPages 0")
    void semCorrespondencia() {
        var corpo = api.get("/comprovantes?indexador1=NAO-EXISTE").status(200)
                .cumpreContrato("PaginaComprovantes").json();
        assertTrue(corpo.get("items").isEmpty());
        assertEquals(0, corpo.get("pagination").get("totalElements").asInt());
        assertEquals(0, corpo.get("pagination").get("totalPages").asInt());
    }

    @Test
    @DisplayName("Igualdade estrita de caixa: diferença de maiúsculas/minúsculas não casa (D3)")
    void igualdadeEstritaDeCaixa() {
        // o seed tem "PIX-A1" no 01: a versão minúscula não casa
        assertTrue(api.get("/comprovantes?indexador1=pix-a1").status(200).json().get("items").isEmpty());
        // o seed tem as duas grafias: cada uma casa apenas com a sua linha
        assertEquals(List.of("06"), sufixos(api.get("/comprovantes?indexador1=pix-case").status(200).json()));
        assertEquals(List.of("07"), sufixos(api.get("/comprovantes?indexador1=PIX-CASE").status(200).json()));
    }

    // --------------------------------------------------------------- paginação

    @Test
    @DisplayName("Paginação por offset: page=2&size=3 traz o 4º, 5º e 6º da ordem fixa")
    void paginacao() {
        var corpo = api.get("/comprovantes?page=2&size=3").status(200).cumpreContrato("PaginaComprovantes").json();
        assertEquals(List.of("05", "04", "07"), sufixos(corpo));
        var pagination = corpo.get("pagination");
        assertEquals(2, pagination.get("page").asInt());
        assertEquals(3, pagination.get("size").asInt());
        assertEquals(7, pagination.get("totalElements").asInt());
        assertEquals(3, pagination.get("totalPages").asInt());
    }

    @Test
    @DisplayName("Parâmetros page e size em branco valem como ausentes (padrões 1 e 20)")
    void emBranco() {
        var pagination = api.get("/comprovantes?page=&size=").status(200).json().get("pagination");
        assertEquals(1, pagination.get("page").asInt());
        assertEquals(20, pagination.get("size").asInt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "101"})
    @DisplayName("size fora de 1 a 100: 400 antes de tocar o banco, citando o intervalo aceito")
    void sizeForaDaFaixa(String size) {
        var resposta = api.get("/comprovantes?size=" + size).status(400).cumpreContrato("ProblemDetails");
        assertTrue(resposta.cabecalho("Content-Type").startsWith("application/problem+json"));
        assertEquals(List.of("size"), parametrosComErro(resposta.json()));
        assertEquals("deve ser um inteiro de 1 a 100", mensagemDe(resposta.json(), "size"));
    }

    @Test
    @DisplayName("page 0: 400 citando que precisa ser maior ou igual a 1")
    void pageZero() {
        var resposta = api.get("/comprovantes?page=0").status(400).cumpreContrato("ProblemDetails");
        assertEquals(List.of("page"), parametrosComErro(resposta.json()));
        assertEquals("deve ser um inteiro maior ou igual a 1", mensagemDe(resposta.json(), "page"));
    }

    @Test
    @DisplayName("Página além da última: 200 com items vazio e total real")
    void alemDaUltima() {
        var corpo = api.get("/comprovantes?page=99").status(200).cumpreContrato("PaginaComprovantes").json();
        assertTrue(corpo.get("items").isEmpty());
        assertEquals(7, corpo.get("pagination").get("totalElements").asInt());
    }

    // ---------------------------------------------------------- entrada estrita

    @Test
    @DisplayName("Parâmetro desconhecido: 400 citando o nome, sem ignorar em silêncio")
    void parametroDesconhecido() {
        var resposta = api.get("/comprovantes?pagina=1").status(400).cumpreContrato("ProblemDetails");
        assertTrue(resposta.cabecalho("Content-Type").startsWith("application/problem+json"));
        assertEquals(List.of("pagina"), parametrosComErro(resposta.json()));
        assertEquals("parâmetro de consulta desconhecido", mensagemDe(resposta.json(), "pagina"));
    }

    @Test
    @DisplayName("Desconhecido junto de inválido: errors lista todos, desconhecidos primeiro")
    void variosErros() {
        var resposta = api.get("/comprovantes?pagina=1&indexador1=").status(400)
                .cumpreContrato("ProblemDetails").json();
        assertEquals(List.of("pagina", "indexador1"), parametrosComErro(resposta));
        assertEquals("parâmetro de consulta desconhecido", mensagemDe(resposta, "pagina"));
        assertEquals("não pode ser vazio", mensagemDe(resposta, "indexador1"));
    }

    @Test
    @DisplayName("Indexador presente e vazio: 400, pois filtro vazio é engano do cliente")
    void indexadorVazio() {
        var resposta = api.get("/comprovantes?indexador1=").status(400).cumpreContrato("ProblemDetails");
        assertEquals(List.of("indexador1"), parametrosComErro(resposta.json()));
        assertEquals("não pode ser vazio", mensagemDe(resposta.json(), "indexador1"));
    }

    // ------------------------------------------------- somente leitura e erros

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "PATCH", "DELETE"})
    @DisplayName("Métodos de escrita não existem em /comprovantes: 405 application/problem+json")
    void escritaNaoExiste(String metodo) {
        var resposta = api.enviar(metodo, "/comprovantes").status(405).cumpreContrato("ProblemDetails");
        assertTrue(resposta.cabecalho("Content-Type").startsWith("application/problem+json"));
        assertTrue(resposta.cabecalho("Allow").contains("GET"));
    }

    @Test
    @DisplayName("size não numérico: 400, não 500")
    void sizeNaoNumerico() {
        var resposta = api.get("/comprovantes?size=abc").status(400).cumpreContrato("ProblemDetails");
        assertEquals(List.of("size"), parametrosComErro(resposta.json()));
    }

    @Test
    @DisplayName("As cinco posições são aceitas: indexador 3 a 5 filtram sem erro de contrato")
    void cincoPosicoes() {
        // o seed não usa posição 3 a 5: o filtro casa com nada, mas a requisição é válida (200 dentro do contrato)
        var resposta = api.get("/comprovantes?indexador3=x&indexador4=y&indexador5=z").status(200)
                .cumpreContrato("PaginaComprovantes");
        assertTrue(resposta.json().get("items").isEmpty());
    }

    // ------------------------------------------- entrada estrita (nulo, repetição, codificação)

    @Test
    @DisplayName("Filtro com caractere nulo: 400 em indexador2, não 500 do Postgres")
    void indexadorComNulo() {
        var resposta = api.get("/comprovantes?indexador2=%00").status(400).cumpreContrato("ProblemDetails");
        assertEquals(List.of("indexador2"), parametrosComErro(resposta.json()));
        assertEquals("não pode conter o caractere nulo", mensagemDe(resposta.json(), "indexador2"));
    }

    @Test
    @DisplayName("Filtro com quebra de linha é aceito: a emissão também aceita esse texto")
    void indexadorComQuebraDeLinha() {
        api.get("/comprovantes?indexador1=PIX%0AA1").status(200).cumpreContrato("PaginaComprovantes");
    }

    @Test
    @DisplayName("Indexador repetido: 400 com o nome, em vez de lista vazia")
    void indexadorRepetido() {
        var resposta = api.get("/comprovantes?indexador2=a&indexador2=b").status(400).cumpreContrato("ProblemDetails");
        assertEquals(List.of("indexador2"), parametrosComErro(resposta.json()));
        assertEquals("não pode ser repetido", mensagemDe(resposta.json(), "indexador2"));
    }

    @Test
    @DisplayName("Repetido junto de outro erro: exatamente dois erros, um por parâmetro")
    void repetidoComOutroErro() {
        var resposta = api.get("/comprovantes?indexador2=a&indexador2=b&size=101").status(400)
                .cumpreContrato("ProblemDetails");
        assertEquals(List.of("indexador2", "size"), parametrosComErro(resposta.json()));
    }

    @Test
    @DisplayName("size repetido: um erro só (repetido), sem erro de conteúdo do valor juntado por vírgula")
    void sizeRepetido() {
        var resposta = api.get("/comprovantes?size=10&size=20").status(400).cumpreContrato("ProblemDetails");
        assertEquals(List.of("size"), parametrosComErro(resposta.json()));
        assertEquals("não pode ser repetido", mensagemDe(resposta.json(), "size"));
    }

    @Test
    @DisplayName("Codificação inválida na query (surrogate isolado): 400 application/problem+json, não 500")
    void codificacaoInvalida() {
        // URI.create preserva o %ED%A0%80 como veio; o cliente não pode recodificá-lo
        var resposta = api.get("/comprovantes?indexador2=%ED%A0%80").status(400).cumpreContrato("ProblemDetails");
        assertTrue(resposta.cabecalho("Content-Type").startsWith("application/problem+json"));
        assertEquals("Requisição inválida", resposta.json().get("title").asString());
        assertEquals("A codificação dos parâmetros de consulta é inválida (esperado UTF-8).",
                resposta.json().get("detail").asString());
    }

    // ------------------------------------------- linha gravada com número acima de 64 bits

    @Test
    @DisplayName("Número acima de 64 bits gravado antes da validação: 200 e o número exato no corpo")
    void numeroAcimaDe64Bits() throws SQLException {
        try (var conexao = BancoDeTeste.conexaoAdmin();
                var st = conexao.createStatement()) {
            st.execute("""
                    INSERT INTO comprovantes.comprovante
                      (id_comprovante, id_modelo, versao, valores, indexadores, data_hora_emissao)
                    VALUES
                      ('aaaaaaaa-0000-0000-0000-000000000008', 'COMPPIX', 2,
                       '{"valor": "1.00", "numero_lote": 9223372036854775808}'::jsonb,
                       '{"1": "LOTE-GRANDE"}'::jsonb,
                       '2026-12-19T10:00:00-03')
                    """);
        }
        try {
            var resposta = api.get("/comprovantes?indexador1=LOTE-GRANDE").status(200)
                    .cumpreContrato("PaginaComprovantes");
            assertTrue(resposta.corpo().contains("\"numero_lote\":9223372036854775808"), resposta.corpo());
        } finally {
            try (var conexao = BancoDeTeste.conexaoAdmin();
                    var st = conexao.createStatement()) {
                st.execute("DELETE FROM comprovantes.comprovante WHERE id_comprovante = 'aaaaaaaa-0000-0000-0000-000000000008'");
            }
        }
    }
}