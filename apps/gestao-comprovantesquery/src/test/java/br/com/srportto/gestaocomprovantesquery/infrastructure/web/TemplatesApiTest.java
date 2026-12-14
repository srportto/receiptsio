package br.com.srportto.gestaocomprovantesquery.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantesquery.BancoDeTeste;
import br.com.srportto.gestaocomprovantesquery.ClienteApi;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;

/**
 * API de ponta a ponta das listagens e dos detalhes de templates: servidor real, PostgreSQL real com o seed e a role
 * de leitura. Toda resposta, de sucesso ou de erro, também é validada contra os schemas do {@code openapi.yaml}.
 *
 * <p>Seed: COMPPIX v2 usa o template estrutural e o variável "PIX v2"; "Estrutura PIX v3 (rascunho)" tem 4 campos.
 * Templates criados pelos testes são inseridos pelo superusuário e removidos no {@code finally}.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TemplatesApiTest {

    private static final String UUID_INEXISTENTE = "0190a1b2-0000-7000-8000-00000000ffff";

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
            nomes.add(item.get("nome").asString());
        }
        return nomes;
    }

    /** Lê uma coluna escalar pelo superusuário (a aplicação só lê). */
    private static String consultar(String sql) throws SQLException {
        try (var conexao = BancoDeTeste.conexaoAdmin(); var st = conexao.createStatement();
                var rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getString(1);
        }
    }

    /** Executa DML/DDL pelo superusuário. */
    private static void executar(String sql) throws SQLException {
        try (var conexao = BancoDeTeste.conexaoAdmin(); var st = conexao.createStatement()) {
            st.executeUpdate(sql);
        }
    }

    private static String idTemplateDoModelo(String coluna, String idModelo, int versao) throws SQLException {
        return consultar("SELECT " + coluna + " FROM catalogo.modelo WHERE id_modelo = '" + idModelo
                + "' AND versao = " + versao);
    }

    // ---------------------------------------------------------------- listagem

    @Test
    @DisplayName("situacao=RASCUNHO em estruturais: os dois rascunhos do seed, em ordem de nome")
    void rascunhosEstruturais() {
        var corpo = api.get("/templates-estruturais?situacao=RASCUNHO").status(200)
                .cumpreContrato("PaginaTemplates").json();
        assertEquals(List.of("Estrutura Boleto v2 (rascunho)", "Estrutura PIX v3 (rascunho)"), nomes(corpo));
        for (JsonNode item : corpo.get("items")) {
            assertEquals("RASCUNHO", item.get("situacao").asString());
        }
    }

    @Test
    @DisplayName("quantidadeCampos: 'Estrutura PIX v3 (rascunho)' tem 4 associações")
    void quantidadeDeCampos() {
        var corpo = api.get("/templates-estruturais?situacao=RASCUNHO").status(200)
                .cumpreContrato("PaginaTemplates").json();
        for (JsonNode item : corpo.get("items")) {
            if ("Estrutura PIX v3 (rascunho)".equals(item.get("nome").asString())) {
                assertEquals(4, item.get("quantidadeCampos").asInt());
                return;
            }
        }
        throw new AssertionError("template 'Estrutura PIX v3 (rascunho)' ausente: " + corpo);
    }

    @Test
    @DisplayName("Template variável sem campos aparece na listagem com quantidadeCampos 0")
    void templateSemCamposTemZero() throws SQLException {
        String id = consultar("INSERT INTO catalogo.template_variavel (nome_template) "
                + "VALUES ('Variavel Sem Campos Teste') RETURNING id_template_variavel");
        try {
            var corpo = api.get("/templates-variaveis?nome=sem%20campos").status(200)
                    .cumpreContrato("PaginaTemplates").json();
            boolean achou = false;
            for (JsonNode item : corpo.get("items")) {
                if (id.equals(item.get("idTemplate").asString())) {
                    assertEquals(0, item.get("quantidadeCampos").asInt());
                    achou = true;
                }
            }
            assertTrue(achou, "template criado sem campos ausente da listagem: " + corpo);
        } finally {
            executar("DELETE FROM catalogo.template_variavel WHERE id_template_variavel = '" + id + "'");
        }
    }

    @Test
    @DisplayName("Filtro nome=pix em variáveis: só templates com 'pix' no nome")
    void filtroPorNome() {
        var corpo = api.get("/templates-variaveis?nome=pix").status(200).cumpreContrato("PaginaTemplates").json();
        var nomes = nomes(corpo);
        assertTrue(!nomes.isEmpty(), "o seed tem templates variáveis com 'pix'");
        for (String nome : nomes) {
            assertTrue(nome.toLowerCase().contains("pix"), "nome sem 'pix': " + nome);
        }
    }

    // ----------------------------------------------------------------- detalhe

    @Test
    @DisplayName("Detalhe do estrutural do COMPPIX v2: PUBLICADO, campos em ordem, modelosQueUsam e sem ETag")
    void detalheEstruturalPublicado() throws SQLException {
        String id = idTemplateDoModelo("id_template_estrutural", "COMPPIX", 2);
        var resposta = api.get("/templates-estruturais/" + id).status(200)
                .cumpreContrato("TemplateEstruturalDetalhe");
        assertEquals("", resposta.cabecalho("ETag"), "o detalhe não pode trazer ETag");
        var corpo = resposta.json();
        assertEquals("PUBLICADO", corpo.get("situacao").asString());

        int anterior = 0;
        for (JsonNode campo : corpo.get("campos")) {
            int ordem = campo.get("ordem").asInt();
            assertTrue(ordem > anterior, "campos fora de ordem crescente");
            anterior = ordem;
        }
        assertTrue(anterior > 0, "o template do COMPPIX v2 tem campos");

        var usos = corpo.get("modelosQueUsam");
        assertEquals(1, usos.size());
        assertEquals("COMPPIX", usos.get(0).get("idModelo").asString());
        assertEquals(2, usos.get(0).get("versao").asInt());
        assertEquals("ATIVO", usos.get(0).get("situacao").asString());
    }

    @Test
    @DisplayName("Detalhe do variável do COMPPIX v2: também dentro do contrato, sem ETag")
    void detalheVariavel() throws SQLException {
        String id = idTemplateDoModelo("id_template_variavel", "COMPPIX", 2);
        var resposta = api.get("/templates-variaveis/" + id).status(200)
                .cumpreContrato("TemplateVariavelDetalhe");
        assertEquals("", resposta.cabecalho("ETag"));
        assertEquals("PUBLICADO", resposta.json().get("situacao").asString());
    }

    @Test
    @DisplayName("Template órfão (nenhum modelo o usa): 200 com modelosQueUsam vazio")
    void templateOrfao() throws SQLException {
        String id = consultar("INSERT INTO catalogo.template_estrutural (nome_template) "
                + "VALUES ('Orfao Teste') RETURNING id_template_estrutural");
        try {
            var corpo = api.get("/templates-estruturais/" + id).status(200)
                    .cumpreContrato("TemplateEstruturalDetalhe").json();
            assertTrue(corpo.get("modelosQueUsam").isEmpty());
            assertTrue(corpo.get("campos").isEmpty());
        } finally {
            executar("DELETE FROM catalogo.template_estrutural WHERE id_template_estrutural = '" + id + "'");
        }
    }

    @Test
    @DisplayName("Template inexistente: 404 application/problem+json, title 'Template não encontrado'")
    void inexistente() {
        var resposta = api.get("/templates-estruturais/" + UUID_INEXISTENTE).status(404)
                .cumpreContrato("ProblemDetails");
        assertTrue(resposta.cabecalho("Content-Type").startsWith("application/problem+json"));
        assertEquals("Template não encontrado", resposta.json().get("title").asString());
        api.get("/templates-variaveis/" + UUID_INEXISTENTE).status(404).cumpreContrato("ProblemDetails");
    }

    @Test
    @DisplayName("Tipo errado: id de template estrutural em /templates-variaveis/{id} dá 404")
    void tipoErrado() throws SQLException {
        String idEstrutural = idTemplateDoModelo("id_template_estrutural", "COMPPIX", 2);
        api.get("/templates-variaveis/" + idEstrutural).status(404).cumpreContrato("ProblemDetails");
    }

    // ------------------------------------------------------------- validação

    @Test
    @DisplayName("situacao de modelo (ATIVO) em templates: 400 citando situacao")
    void situacaoDeModeloEmTemplate() {
        var resposta = api.get("/templates-estruturais?situacao=ATIVO").status(400).cumpreContrato("ProblemDetails");
        assertEquals(List.of("situacao"), parametrosComErro(resposta.json()));
    }

    @Test
    @DisplayName("nome vazio em templates: 400 citando nome")
    void nomeVazio() {
        var resposta = api.get("/templates-variaveis?nome=").status(400).cumpreContrato("ProblemDetails");
        assertEquals(List.of("nome"), parametrosComErro(resposta.json()));
    }

    @Test
    @DisplayName("idTemplate que não é UUID: 400 citando idTemplate, nas duas rotas de detalhe")
    void idTemplateInvalido() {
        var estrutural = api.get("/templates-estruturais/abc").status(400).cumpreContrato("ProblemDetails");
        assertEquals(List.of("idTemplate"), parametrosComErro(estrutural.json()));
        var variavel = api.get("/templates-variaveis/abc").status(400).cumpreContrato("ProblemDetails");
        assertEquals(List.of("idTemplate"), parametrosComErro(variavel.json()));
    }

    // ------------------------------------------------- uso e indexador 1 na listagem

    /** Item da listagem cujo nome é exatamente o dado; o filtro de nome traz também os que o contêm. */
    private static JsonNode itemPorNome(JsonNode pagina, String nome) {
        for (JsonNode item : pagina.get("items")) {
            if (nome.equals(item.get("nome").asString())) {
                return item;
            }
        }
        throw new AssertionError("template ausente da listagem: " + nome + " em " + pagina);
    }

    @Test
    @DisplayName("Uso do template: dois modelos referenciam o estrutural, então quantidadeModelosQueUsam = 2")
    void usoDoTemplate() throws SQLException {
        String estrutural = consultar("INSERT INTO catalogo.template_estrutural (nome_template) "
                + "VALUES ('ZZUSOAPI Estrutural') RETURNING id_template_estrutural");
        String variavel = consultar("INSERT INTO catalogo.template_variavel (nome_template) "
                + "VALUES ('ZZUSOAPI Variavel') RETURNING id_template_variavel");
        try {
            for (String idModelo : List.of("ZZUSOA", "ZZUSOB")) {
                executar("INSERT INTO catalogo.modelo (id_modelo, versao, descricao, situacao, id_template_estrutural,"
                        + " id_template_variavel) VALUES ('" + idModelo + "', 1, 'Modelo de teste', 'RASCUNHO', '"
                        + estrutural + "', '" + variavel + "')");
            }
            var corpo = api.get("/templates-estruturais?nome=ZZUSOAPI").status(200)
                    .cumpreContrato("PaginaTemplates").json();
            assertEquals(2, itemPorNome(corpo, "ZZUSOAPI Estrutural").get("quantidadeModelosQueUsam").asInt());
        } finally {
            executar("DELETE FROM catalogo.modelo WHERE id_modelo IN ('ZZUSOA', 'ZZUSOB')");
            executar("DELETE FROM catalogo.template_estrutural WHERE id_template_estrutural = '" + estrutural + "'");
            executar("DELETE FROM catalogo.template_variavel WHERE id_template_variavel = '" + variavel + "'");
        }
    }

    @Test
    @DisplayName("Template sem uso: nenhum modelo o referencia, então quantidadeModelosQueUsam = 0")
    void templateSemUso() throws SQLException {
        String id = consultar("INSERT INTO catalogo.template_estrutural (nome_template) "
                + "VALUES ('ZZSEMUSOAPI Estrutural') RETURNING id_template_estrutural");
        try {
            var corpo = api.get("/templates-estruturais?nome=ZZSEMUSOAPI").status(200)
                    .cumpreContrato("PaginaTemplates").json();
            assertEquals(0, itemPorNome(corpo, "ZZSEMUSOAPI Estrutural").get("quantidadeModelosQueUsam").asInt());
        } finally {
            executar("DELETE FROM catalogo.template_estrutural WHERE id_template_estrutural = '" + id + "'");
        }
    }

    @Test
    @DisplayName("Indexador 1 no seed: PIX v3 (rascunho) traz true e Boleto v2 (rascunho) traz false")
    void indexador1NoSeed() {
        var corpo = api.get("/templates-estruturais?situacao=RASCUNHO").status(200)
                .cumpreContrato("PaginaTemplates").json();
        assertEquals(true, itemPorNome(corpo, "Estrutura PIX v3 (rascunho)").get("possuiIndexador1").asBoolean());
        assertEquals(false, itemPorNome(corpo, "Estrutura Boleto v2 (rascunho)").get("possuiIndexador1").asBoolean());
    }

    @Test
    @DisplayName("Indexador em template variável: possuiIndexador1 nulo em todos os itens")
    void indexadorEmTemplateVariavelEhNulo() {
        var corpo = api.get("/templates-variaveis").status(200).cumpreContrato("PaginaTemplates").json();
        assertTrue(!corpo.get("items").isEmpty());
        for (JsonNode item : corpo.get("items")) {
            assertTrue(item.get("possuiIndexador1").isNull(), item.get("nome").asString());
        }
    }

    // ------------------------------------------------------- somente leitura

    @Test
    @DisplayName("Escrita nas cinco rotas novas: 405 application/problem+json")
    void escritaNasRotasNovas() throws SQLException {
        String estrutural = idTemplateDoModelo("id_template_estrutural", "COMPPIX", 2);
        String variavel = idTemplateDoModelo("id_template_variavel", "COMPPIX", 2);
        List<String> caminhos = List.of("/campos", "/templates-estruturais", "/templates-variaveis",
                "/templates-estruturais/" + estrutural, "/templates-variaveis/" + variavel);
        for (String caminho : caminhos) {
            for (String metodo : List.of("POST", "PUT", "PATCH", "DELETE")) {
                api.enviar(metodo, caminho).status(405).cumpreContrato("ProblemDetails");
            }
        }
    }
}
