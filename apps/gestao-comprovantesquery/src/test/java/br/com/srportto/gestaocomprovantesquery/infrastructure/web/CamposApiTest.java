package br.com.srportto.gestaocomprovantesquery.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantesquery.BancoDeTeste;
import br.com.srportto.gestaocomprovantesquery.ClienteApi;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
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
 * API de ponta a ponta da listagem de campos: servidor real, PostgreSQL real com o seed e a role de leitura. Toda
 * resposta, de sucesso ou de erro, também é validada contra os schemas de {@code docs/contratos-rest/.../openapi.yaml}.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CamposApiTest {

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

    private static List<String> parametrosComErro(JsonNode problema) {
        var nomes = new ArrayList<String>();
        for (JsonNode erro : problema.get("errors")) {
            nomes.add(erro.get("parametro").asString());
        }
        return nomes;
    }

    private static List<String> nomes(JsonNode pagina) {
        var nomes = new ArrayList<String>();
        for (JsonNode item : pagina.get("items")) {
            nomes.add(item.get("nomeCampo").asString());
        }
        return nomes;
    }

    /** Oráculo: o total e a ordem da spec (nomeCampo sem distinguir maiúsculas, tipoDado, idCampo), direto no banco. */
    private static long totalDeCampos() throws SQLException {
        try (var conexao = BancoDeTeste.conexaoAdmin(); var st = conexao.createStatement();
                var rs = st.executeQuery("SELECT count(*) FROM catalogo.campo")) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static List<Long> idsNaOrdemDoBanco(int limite) throws SQLException {
        var ids = new ArrayList<Long>();
        try (var conexao = BancoDeTeste.conexaoAdmin(); var st = conexao.createStatement();
                var rs = st.executeQuery("SELECT id_campo FROM catalogo.campo "
                        + "ORDER BY lower(nome_campo) COLLATE \"C\", tipo_dado, id_campo LIMIT " + limite)) {
            while (rs.next()) {
                ids.add(rs.getLong(1));
            }
        }
        return ids;
    }

    @Test
    @DisplayName("Todos os campos com size=100: total igual a count(*) e itens na ordem da spec")
    void todosOsCampos() throws SQLException {
        var corpo = api.get("/campos?size=100").status(200).cumpreContrato("PaginaCampos").json();
        long total = totalDeCampos();
        assertEquals(total, corpo.get("pagination").get("totalElements").asLong());

        var idsEsperados = idsNaOrdemDoBanco(100);
        var idsRecebidos = new ArrayList<Long>();
        for (JsonNode item : corpo.get("items")) {
            idsRecebidos.add(item.get("idCampo").asLong());
        }
        assertEquals(idsEsperados, idsRecebidos);
    }

    @Test
    @DisplayName("Filtro nome=PIX: traz chave_pix_recebedor e nenhum nome sem 'pix'")
    void filtroPorParteDoNome() {
        var corpo = api.get("/campos?nome=PIX").status(200).cumpreContrato("PaginaCampos").json();
        var nomes = nomes(corpo);
        assertTrue(nomes.contains("chave_pix_recebedor"), nomes.toString());
        for (String nome : nomes) {
            assertTrue(nome.toLowerCase().contains("pix"), "nome sem 'pix': " + nome);
        }
    }

    @Test
    @DisplayName("Filtro tipoDado=DECIMAL: todos os itens são DECIMAL e há ao menos um")
    void filtroPorTipo() {
        var corpo = api.get("/campos?tipoDado=DECIMAL").status(200).cumpreContrato("PaginaCampos").json();
        assertFalse(corpo.get("items").isEmpty());
        for (JsonNode item : corpo.get("items")) {
            assertEquals("DECIMAL", item.get("tipoDado").asString());
        }
    }

    @Test
    @DisplayName("Curinga nome=%25 tratado como literal: nenhum campo do seed tem '%' no nome")
    void curingaComoLiteral() {
        var corpo = api.get("/campos?nome=%25").status(200).cumpreContrato("PaginaCampos").json();
        assertTrue(corpo.get("items").isEmpty(), "o % não pode funcionar como curinga: " + corpo);
        assertEquals(0, corpo.get("pagination").get("totalElements").asInt());
    }

    @Test
    @DisplayName("Filtro sem resultado: 200, items vazio, totalElements 0 e totalPages 0")
    void semResultado() {
        var corpo = api.get("/campos?nome=zzz_nao_existe_zzz").status(200).cumpreContrato("PaginaCampos").json();
        assertTrue(corpo.get("items").isEmpty());
        assertEquals(0, corpo.get("pagination").get("totalElements").asInt());
        assertEquals(0, corpo.get("pagination").get("totalPages").asInt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "PATCH", "DELETE"})
    @DisplayName("Métodos de escrita em /campos: 405 application/problem+json")
    void escritaNaoExiste(String metodo) {
        var resposta = api.enviar(metodo, "/campos").status(405).cumpreContrato("ProblemDetails");
        assertTrue(resposta.cabecalho("Content-Type").startsWith("application/problem+json"));
    }

    @Test
    @DisplayName("tipoDado fora do domínio: 400 com errors citando tipoDado, sem consultar o banco")
    void tipoDadoDesconhecido() {
        var resposta = api.get("/campos?tipoDado=MOEDA").status(400).cumpreContrato("ProblemDetails");
        assertTrue(resposta.cabecalho("Content-Type").startsWith("application/problem+json"));
        assertEquals(List.of("tipoDado"), parametrosComErro(resposta.json()));
    }

    @Test
    @DisplayName("Vários erros juntos: errors lista tipoDado e size")
    void variosErros() {
        var resposta = api.get("/campos?tipoDado=MOEDA&size=500").status(400).cumpreContrato("ProblemDetails");
        assertEquals(List.of("tipoDado", "size"), parametrosComErro(resposta.json()));
    }

    @Test
    @DisplayName("nome vazio: 400 com errors citando nome")
    void nomeVazio() {
        var resposta = api.get("/campos?nome=").status(400).cumpreContrato("ProblemDetails");
        assertEquals(List.of("nome"), parametrosComErro(resposta.json()));
    }

    @Test
    @DisplayName("nome com caractere de controle (NUL): 400 com errors citando nome, não 500")
    void nomeComCaractereDeControle() {
        var resposta = api.get("/campos?nome=%00").status(400).cumpreContrato("ProblemDetails");
        assertEquals(List.of("nome"), parametrosComErro(resposta.json()));
    }

    @Test
    @DisplayName("Codificação inválida na query de /campos: 400 application/problem+json, não 500")
    void codificacaoInvalidaEmCampos() {
        // a falha ocorre na leitura dos parâmetros pelo container, por isso vale para todas as rotas da query
        var resposta = api.get("/campos?nome=%ED%A0%80").status(400).cumpreContrato("ProblemDetails");
        assertTrue(resposta.cabecalho("Content-Type").startsWith("application/problem+json"));
        assertEquals("A codificação dos parâmetros de consulta é inválida (esperado UTF-8).",
                resposta.json().get("detail").asString());
    }
}
