package br.com.srportto.gestaocomprovantescommand;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.sql.Statement;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Fumaça do banco de teste: migrations até a v1.0.08 aplicadas e a role de escrita enxerga o catálogo. */
class BancoDeTesteTest {

    @Test
    @DisplayName("A role catalogo_escrita lê o seed: 6 modelos e 4 templates estruturais PUBLICADO (backfill v1.0.08)")
    void seedVisivelPelaRoleDeEscrita() throws SQLException {
        try (var conexao = BancoDeTeste.conexaoEscrita(); var st = conexao.createStatement()) {
            assertEquals("catalogo_escrita", texto(st, "SELECT current_user"));
            // só os modelos do seed: os testes de persistência criam outros (IT*)
            assertEquals(6, contar(st,
                    "SELECT count(*) FROM catalogo.modelo WHERE id_modelo IN ('COMPPIX', 'COMPTED', 'COMPBOL')"));
            assertEquals(4, contar(st,
                    "SELECT count(*) FROM catalogo.template_estrutural WHERE situacao = 'PUBLICADO'"));
        }
    }

    @Test
    @DisplayName("Sem a imagem do catálogo, a falha nomeia a imagem e diz como construí-la")
    void imagemAusenteFalhaComMensagemClara() {
        var erro = assertThrows(IllegalStateException.class,
                () -> BancoDeTeste.exigirImagem("imagem-inexistente-receiptsio:0.0"));
        assertTrue(erro.getMessage().contains("imagem-inexistente-receiptsio:0.0"), erro.getMessage());
        assertTrue(erro.getMessage().contains("docker compose"), erro.getMessage());
    }

    private static int contar(Statement st, String sql) throws SQLException {
        try (var rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static String texto(Statement st, String sql) throws SQLException {
        try (var rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getString(1);
        }
    }
}
