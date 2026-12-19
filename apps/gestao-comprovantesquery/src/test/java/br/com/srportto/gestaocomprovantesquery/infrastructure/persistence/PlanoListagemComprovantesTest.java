package br.com.srportto.gestaocomprovantesquery.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantesquery.BancoDeTeste;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;

/**
 * Plano da listagem de comprovantes com volume sintético (10 mil linhas), num PostgreSQL descartável deste
 * teste. Não usa o banco de desenvolvimento. O planejador não é forçado: o teste confere o plano real, com o
 * índice GIN de {@code indexadores} na consulta com filtro e o índice btree da ordem fixa na listagem sem
 * filtro. Os planos são impressos para conferência.
 */
class PlanoListagemComprovantesTest {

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

    /**
     * Volume sintético em lote, por SQL de conjunto. O par FK (COMPPIX, 2) existe no seed do catálogo. O
     * indexador 1 é único por linha (o filtro casa exatamente uma linha); o indexador 2 repete em ciclos de
     * 100. A emissão avança um minuto por linha, para não haver empate na ordem.
     */
    private static void popular(Connection conexao) throws SQLException {
        try (var st = conexao.createStatement()) {
            st.execute("""
                    INSERT INTO comprovantes.comprovante (id_modelo, versao, valores, indexadores, data_hora_emissao)
                    SELECT 'COMPPIX', 2,
                      jsonb_build_object('valor', 'SINTETICO-' || g),
                      jsonb_build_object('1', 'SINTETICO-' || g, '2', 'chave-' || (g % 100)),
                      '2026-01-01 00:00:00-03'::timestamptz + make_interval(mins => g)
                    FROM generate_series(1, 10000) g""");
            st.execute("ANALYZE comprovantes.comprovante");
        }
    }

    /** Executa EXPLAIN (ANALYZE, BUFFERS) do SQL da página, trocando os parâmetros nomeados por literais. */
    private static String plano(Connection conexao, String sql) throws SQLException {
        var texto = new StringBuilder();
        try (var st = conexao.createStatement(); var rs = st.executeQuery("EXPLAIN (ANALYZE, BUFFERS) " + sql)) {
            while (rs.next()) {
                texto.append(rs.getString(1)).append('\n');
            }
        }
        return texto.toString();
    }

    @Test
    @DisplayName("Listagem com filtro por indexador: o plano usa o índice GIN (contenção @>)")
    void planoComFiltroUsaGin() throws SQLException {
        String sql = ComprovantesJdbc.sqlPagina(List.of(1))
                .replace(":f1", "'{\"1\": \"SINTETICO-4242\"}'::jsonb")
                .replace(":limite", "20")
                .replace(":deslocamento", "0");
        try (var conexao = BancoDeTeste.conexaoAdmin(banco)) {
            String plano = plano(conexao, sql);
            System.out.println("EXPLAIN listagem de comprovantes com filtro (posição 1):\n" + plano);
            assertTrue(plano.contains("ix_comprovante_indexadores_gin"), plano);
        }
    }

    @Test
    @DisplayName("Listagem sem filtro: o plano usa o índice btree da ordem fixa (emissão DESC, id DESC)")
    void planoSemFiltroUsaBtree() throws SQLException {
        String sql = ComprovantesJdbc.sqlPagina(List.of())
                .replace(":limite", "20")
                .replace(":deslocamento", "0");
        try (var conexao = BancoDeTeste.conexaoAdmin(banco)) {
            String plano = plano(conexao, sql);
            System.out.println("EXPLAIN listagem de comprovantes sem filtro:\n" + plano);
            assertTrue(plano.contains("ix_comprovante_emissao_desc"), plano);
        }
    }
}