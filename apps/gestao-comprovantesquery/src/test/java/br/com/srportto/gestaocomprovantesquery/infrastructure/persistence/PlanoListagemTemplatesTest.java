package br.com.srportto.gestaocomprovantesquery.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantesquery.BancoDeTeste;
import br.com.srportto.gestaocomprovantesquery.domain.model.TipoTemplate;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;

/**
 * Plano da listagem de templates com volume sintético (10 mil estruturais, 10 mil variáveis e 20 mil modelos), num
 * PostgreSQL descartável deste teste. Não usa o banco de desenvolvimento. O planejador não é forçado: o teste confere
 * o plano real, com os índices de {@code modelo} e de associação e com as subconsultas rodando só para as linhas da
 * página.
 */
class PlanoListagemTemplatesTest {

    private static final Pattern LOOPS = Pattern.compile("loops=(\\d+)");

    private static GenericContainer<?> banco;

    @BeforeAll
    static void subirBancoDescartavel() throws SQLException {
        banco = BancoDeTeste.novoContainer();
        banco.start();
        try (var conexao = BancoDeTeste.conexaoAdmin(banco)) {
            popular(conexao);
        }
    }

    @AfterAll
    static void derrubarBancoDescartavel() {
        if (banco != null) {
            banco.stop();
        }
    }

    /** Volume sintético em lote, por SQL de conjunto: cada template tem associações e alguns têm indexador 1. */
    private static void popular(Connection conexao) throws SQLException {
        try (var st = conexao.createStatement()) {
            st.execute("""
                    INSERT INTO catalogo.template_estrutural (nome_template, situacao)
                    SELECT 'Estrutural sintetico ' || g, 'RASCUNHO' FROM generate_series(1, 10000) g""");
            st.execute("""
                    INSERT INTO catalogo.template_variavel (nome_template, situacao)
                    SELECT 'Variavel sintetica ' || g, 'RASCUNHO' FROM generate_series(1, 10000) g""");

            st.execute("""
                    CREATE TEMP TABLE syn_e AS
                    SELECT id_template_estrutural AS id, row_number() OVER (ORDER BY nome_template) AS rn
                    FROM catalogo.template_estrutural WHERE nome_template LIKE 'Estrutural sintetico %'""");
            st.execute("""
                    CREATE TEMP TABLE syn_v AS
                    SELECT id_template_variavel AS id, row_number() OVER (ORDER BY nome_template) AS rn
                    FROM catalogo.template_variavel WHERE nome_template LIKE 'Variavel sintetica %'""");
            st.execute("""
                    CREATE TEMP TABLE syn_c AS
                    SELECT id_campo, row_number() OVER (ORDER BY id_campo) AS rc FROM catalogo.campo""");

            // 4 associações por estrutural; o campo da ordem 1 é o indexador 1 em metade dos templates
            st.execute("""
                    INSERT INTO catalogo.template_estrutural_campo
                      (id_template_estrutural, id_campo, ordem, posicao_indexador, aceita_nulo_vazio)
                    SELECT e.id, c.id_campo, k, CASE WHEN k = 1 AND e.rn % 2 = 0 THEN 1 END, false
                    FROM syn_e e CROSS JOIN generate_series(1, 4) k
                    JOIN syn_c c ON c.rc = ((e.rn + k) % (SELECT count(*) FROM syn_c)) + 1""");
            // 2 associações por variável
            st.execute("""
                    INSERT INTO catalogo.template_variavel_campo
                      (id_template_variavel, id_campo, ordem, aceita_nulo_vazio)
                    SELECT v.id, c.id_campo, k, true
                    FROM syn_v v CROSS JOIN generate_series(1, 2) k
                    JOIN syn_c c ON c.rc = ((v.rn + k) % (SELECT count(*) FROM syn_c)) + 1""");

            // 10 mil modelos, um por template; e 10 mil modelos cujo estrutural é escolhido por (rn * rn) % 10000,
            // então a quantidade de modelos por template varia (0, 1, 2, ...)
            st.execute("""
                    INSERT INTO catalogo.modelo (id_modelo, versao, descricao, situacao,
                      id_template_estrutural, id_template_variavel)
                    SELECT 'SYN' || e.rn, 1, 'Modelo sintetico', 'RASCUNHO', e.id, v.id
                    FROM syn_e e JOIN syn_v v ON v.rn = e.rn""");
            st.execute("""
                    INSERT INTO catalogo.modelo (id_modelo, versao, descricao, situacao,
                      id_template_estrutural, id_template_variavel)
                    SELECT 'SYB' || v.rn, 1, 'Modelo sintetico 2', 'RASCUNHO', e.id, v.id
                    FROM syn_v v JOIN syn_e e ON e.rn = ((v.rn * v.rn) % 10000) + 1""");

            st.execute("ANALYZE catalogo.template_estrutural");
            st.execute("ANALYZE catalogo.template_variavel");
            st.execute("ANALYZE catalogo.template_estrutural_campo");
            st.execute("ANALYZE catalogo.template_variavel_campo");
            st.execute("ANALYZE catalogo.modelo");
        }
    }

    /** Executa EXPLAIN (ANALYZE, BUFFERS) da listagem sem filtros, com a página de {@code limite} itens. */
    private static String plano(Connection conexao, TipoTemplate tipo, int limite) throws SQLException {
        String sql = "EXPLAIN (ANALYZE, BUFFERS) " + CatalogoTemplatesJdbc.sqlListagem(tipo)
                .replace(":situacao", "NULL")
                .replace(":nome", "NULL")
                .replace(":limite", String.valueOf(limite))
                .replace(":deslocamento", "0");
        var texto = new StringBuilder();
        try (var st = conexao.createStatement(); var rs = st.executeQuery(sql)) {
            while (rs.next()) {
                texto.append(rs.getString(1)).append('\n');
            }
        }
        return texto.toString();
    }

    /** Maior número de execuções de um nó do plano: as subconsultas da página rodam uma vez por linha. */
    private static int maiorLoops(String plano) {
        int maior = 0;
        Matcher m = LOOPS.matcher(plano);
        while (m.find()) {
            maior = Math.max(maior, Integer.parseInt(m.group(1)));
        }
        return maior;
    }

    @Test
    @DisplayName("Listagem de estruturais: o plano usa os índices de modelo e de associação, e as subconsultas rodam só para a página")
    void planoDaListagemUsaIndices() throws SQLException {
        try (var conexao = BancoDeTeste.conexaoAdmin(banco)) {
            for (int limite : new int[] { 100, 5 }) {
                String plano = plano(conexao, TipoTemplate.ESTRUTURAL, limite);
                System.out.println("EXPLAIN listagem estrutural (limite " + limite + "):\n" + plano);

                assertTrue(plano.contains("ix_modelo_template_estrutural"), plano);
                assertTrue(plano.contains("uk_template_estrutural_campo_posicao_indexador"), plano);
                assertTrue(plano.contains("SubPlan"), plano);
                assertTrue(maiorLoops(plano) <= limite, "subconsulta executada mais de " + limite + " vezes:\n" + plano);
            }
        }
    }
}
