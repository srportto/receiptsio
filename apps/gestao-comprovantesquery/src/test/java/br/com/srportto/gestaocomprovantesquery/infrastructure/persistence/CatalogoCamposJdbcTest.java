package br.com.srportto.gestaocomprovantesquery.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantesquery.BancoDeTeste;
import br.com.srportto.gestaocomprovantesquery.domain.model.CampoResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.FiltroCampos;
import br.com.srportto.gestaocomprovantesquery.domain.model.TipoDado;
import br.com.srportto.gestaocomprovantesquery.domain.port.out.CatalogoCampos;
import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Listagem de campos contra o seed real (29 campos). Ordem fixa: nome sem caixa, depois tipo e id. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class CatalogoCamposJdbcTest {

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registro) {
        BancoDeTeste.registrar(registro);
    }

    @Autowired
    CatalogoCampos catalogo;

    private static FiltroCampos filtro(String nome, String tipoDado, String page, String size) {
        return FiltroCampos.de(nome, tipoDado, page, size);
    }

    private static long totalNoBanco() throws SQLException {
        try (var conexao = BancoDeTeste.conexaoAdmin();
                var st = conexao.createStatement();
                var rs = st.executeQuery("SELECT count(*) FROM catalogo.campo")) {
            rs.next();
            return rs.getLong(1);
        }
    }

    @Test
    @DisplayName("Sem filtro, size=100: todos os 29 campos do seed, total igual ao count(*) do banco")
    void semFiltro() throws SQLException {
        var pagina = catalogo.listar(filtro(null, null, "1", "100"));
        assertEquals(29, pagina.items().size());
        assertEquals(totalNoBanco(), pagina.pagination().totalElements());
        assertEquals(29, pagina.pagination().totalElements());
    }

    @Test
    @DisplayName("Sem filtro: ordem por nome em minúsculas (ASCII), conferida em Java")
    void ordemFixa() {
        List<CampoResumo> itens = catalogo.listar(filtro(null, null, "1", "100")).items();
        for (int i = 1; i < itens.size(); i++) {
            String anterior = itens.get(i - 1).nomeCampo().toLowerCase();
            String atual = itens.get(i).nomeCampo().toLowerCase();
            assertTrue(anterior.compareTo(atual) <= 0, anterior + " deveria vir antes de " + atual);
        }
    }

    @Test
    @DisplayName("Ordem em bytes (COLLATE \"C\"): zz_b < zzab < ZZac < zzáa, onde en_US daria zzab antes de zz_b")
    void ordemDeBytesDivergeDeEnUs() throws SQLException {
        // Ordem esperada conferida em Java: lower(nome) pela ordem de bytes UTF-8 ('_' 0x5F < 'a' 0x61; 'á' > 'z').
        var nomes = List.of("zz_b", "zzab", "ZZac", "zzáa");
        var esperado = List.of("zz_b", "zzab", "ZZac", "zzáa");
        var copia = new java.util.ArrayList<>(nomes);
        copia.sort((a, b) -> a.toLowerCase(java.util.Locale.ROOT).compareTo(b.toLowerCase(java.util.Locale.ROOT)));
        assertEquals(esperado, copia);
        try (var conexao = BancoDeTeste.conexaoAdmin(); var st = conexao.createStatement()) {
            try {
                for (String nome : nomes) {
                    st.executeUpdate("INSERT INTO catalogo.campo (nome_campo, tipo_dado) VALUES ('" + nome + "', 'TEXTO')");
                }
                var recebidos = catalogo.listar(filtro("zz", null, "1", "100")).items().stream()
                        .map(CampoResumo::nomeCampo).toList();
                assertEquals(esperado, recebidos);
            } finally {
                st.executeUpdate("DELETE FROM catalogo.campo WHERE nome_campo IN ('zz_b', 'zzab', 'ZZac', 'zzáa')");
            }
        }
    }

    @Test
    @DisplayName("nome=PIX traz chave_pix_recebedor e todos os nomes contêm pix (sem distinguir caixa)")
    void nomeContemPix() {
        var itens = catalogo.listar(filtro("PIX", null, "1", "100")).items();
        assertTrue(itens.stream().anyMatch(c -> c.nomeCampo().equals("chave_pix_recebedor")));
        assertTrue(itens.stream().allMatch(c -> c.nomeCampo().toLowerCase().contains("pix")));
    }

    @Test
    @DisplayName("tipoDado=DECIMAL: todos os itens são DECIMAL")
    void tipoDadoDecimal() {
        var pagina = catalogo.listar(filtro(null, "DECIMAL", "1", "100"));
        assertTrue(!pagina.items().isEmpty());
        assertTrue(pagina.items().stream().allMatch(c -> c.tipoDado() == TipoDado.DECIMAL));
        assertEquals(pagina.items().size(), pagina.pagination().totalElements());
    }

    @Test
    @DisplayName("nome=% é literal: nenhum campo contém '%', então vazio e total 0")
    void percentoELiteral() {
        var pagina = catalogo.listar(filtro("%", null, "1", "100"));
        assertTrue(pagina.items().isEmpty());
        assertEquals(0, pagina.pagination().totalElements());
    }

    @Test
    @DisplayName("Página além da última: items vazio e total real")
    void alemDaUltima() {
        var pagina = catalogo.listar(filtro(null, null, "99", "20"));
        assertTrue(pagina.items().isEmpty());
        assertEquals(29, pagina.pagination().totalElements());
        assertEquals(2, pagina.pagination().totalPages());
    }
}
