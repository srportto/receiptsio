package br.com.srportto.gestaocomprovantesquery.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantesquery.BancoDeTeste;
import br.com.srportto.gestaocomprovantesquery.domain.model.FiltroTemplates;
import br.com.srportto.gestaocomprovantesquery.domain.model.TemplateResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.TipoTemplate;
import br.com.srportto.gestaocomprovantesquery.domain.port.out.CatalogoTemplates;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Listagem de templates (os dois tipos) contra o seed real e contra templates criados no teste. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class CatalogoTemplatesJdbcTest {

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registro) {
        BancoDeTeste.registrar(registro);
    }

    @Autowired
    CatalogoTemplates catalogo;

    private static FiltroTemplates filtro(String situacao, String nome, String page, String size) {
        return FiltroTemplates.de(situacao, nome, page, size);
    }

    private static long contagemNoBanco(Connection conexao, String sql, UUID id) throws SQLException {
        try (var ps = conexao.prepareStatement(sql)) {
            ps.setObject(1, id);
            try (var rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    @Test
    @DisplayName("situacao=RASCUNHO no estrutural: exatamente os dois rascunhos do seed, em ordem")
    void rascunhosEstruturais() {
        var nomes = catalogo.listar(TipoTemplate.ESTRUTURAL, filtro("RASCUNHO", null, "1", "100")).items().stream()
                .map(TemplateResumo::nome).toList();
        assertEquals(List.of("Estrutura Boleto v2 (rascunho)", "Estrutura PIX v3 (rascunho)"), nomes);
    }

    @Test
    @DisplayName("quantidadeCampos de cada estrutural igual ao count(*) direto na associação")
    void quantidadeCamposBateComAssociacao() throws SQLException {
        var itens = catalogo.listar(TipoTemplate.ESTRUTURAL, filtro(null, null, "1", "100")).items();
        assertTrue(!itens.isEmpty());
        try (var conexao = BancoDeTeste.conexaoAdmin()) {
            for (var item : itens) {
                long esperado = contagemNoBanco(conexao,
                        "SELECT count(*) FROM catalogo.template_estrutural_campo WHERE id_template_estrutural = ?",
                        item.idTemplate());
                assertEquals(esperado, item.quantidadeCampos(), item.nome());
            }
        }
    }

    @Test
    @DisplayName("nome com _ e % é literal: nome=zz_x traz só 'zz_x teste' (não o 'zzax teste' pelo curinga)")
    void underlineEPercentSaoLiterais() throws SQLException {
        try (var conexao = BancoDeTeste.conexaoAdmin(); var st = conexao.createStatement()) {
            try {
                st.executeUpdate("INSERT INTO catalogo.template_variavel (nome_template) VALUES ('zz_x teste'), ('zzax teste')");
                var nomes = catalogo.listar(TipoTemplate.VARIAVEL, filtro(null, "zz_x", "1", "100")).items().stream()
                        .map(TemplateResumo::nome).toList();
                assertEquals(List.of("zz_x teste"), nomes);
                // Sem % nos nomes do banco, o % do usuário (literal) não pode casar nada.
                assertEquals(0, catalogo.listar(TipoTemplate.VARIAVEL, filtro(null, "%", "1", "100")).items().size());
            } finally {
                st.executeUpdate("DELETE FROM catalogo.template_variavel WHERE nome_template IN ('zz_x teste', 'zzax teste')");
            }
        }
    }

    @Test
    @DisplayName("Paginação de estruturais: page=2 size=2 traz 2 itens do total de 6; page=99 vem vazia com o total")
    void paginacao() {
        var pagina2 = catalogo.listar(TipoTemplate.ESTRUTURAL, filtro(null, null, "2", "2"));
        assertEquals(2, pagina2.items().size());
        assertEquals(6, pagina2.pagination().totalElements());
        var pagina99 = catalogo.listar(TipoTemplate.ESTRUTURAL, filtro(null, null, "99", "2"));
        assertTrue(pagina99.items().isEmpty());
        assertEquals(6, pagina99.pagination().totalElements());
    }

    @Test
    @DisplayName("Template variável sem campos aparece com quantidadeCampos 0")
    void templateSemCamposTemContagemZero() throws SQLException {
        UUID id;
        try (var conexao = BancoDeTeste.conexaoAdmin()) {
            try (var st = conexao.createStatement();
                    var rs = st.executeQuery("INSERT INTO catalogo.template_variavel (nome_template) "
                            + "VALUES ('ZZTESTEVARIAVELSEMCAMPOS') RETURNING id_template_variavel")) {
                rs.next();
                id = rs.getObject(1, UUID.class);
            }
            try {
                var itens = catalogo.listar(TipoTemplate.VARIAVEL, filtro(null, "ZZTESTEVARIAVELSEMCAMPOS", "1", "20"))
                        .items();
                assertEquals(1, itens.size());
                assertEquals(id, itens.getFirst().idTemplate());
                assertEquals(0, itens.getFirst().quantidadeCampos());
            } finally {
                try (var st = conexao.createStatement()) {
                    st.executeUpdate("DELETE FROM catalogo.template_variavel WHERE id_template_variavel = '" + id + "'");
                }
            }
        }
    }

    /** Primeiro item da listagem cujo nome é exatamente o dado (o filtro de nome traz também os que contêm). */
    private TemplateResumo itemPorNome(TipoTemplate tipo, String nome) {
        return catalogo.listar(tipo, filtro(null, nome, "1", "100")).items().stream()
                .filter(item -> nome.equals(item.nome()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("template ausente da listagem: " + nome));
    }

    private static UUID inserirTemplate(Connection conexao, String tabela, String coluna, String nome)
            throws SQLException {
        try (var st = conexao.createStatement();
                var rs = st.executeQuery("INSERT INTO catalogo." + tabela + " (nome_template) VALUES ('" + nome
                        + "') RETURNING " + coluna)) {
            rs.next();
            return rs.getObject(1, UUID.class);
        }
    }

    private static void inserirModeloRascunho(Connection conexao, String idModelo, UUID estrutural, UUID variavel)
            throws SQLException {
        try (var st = conexao.createStatement()) {
            st.executeUpdate("INSERT INTO catalogo.modelo (id_modelo, versao, descricao, situacao,"
                    + " id_template_estrutural, id_template_variavel)"
                    + " VALUES ('" + idModelo + "', 1, 'Modelo de teste', 'RASCUNHO', '" + estrutural + "', '"
                    + variavel + "')");
        }
    }

    @Test
    @DisplayName("Uso do template: dois modelos (rascunhos) referenciam o estrutural, então quantidadeModelosQueUsam = 2")
    void usoDoTemplate() throws SQLException {
        try (var conexao = BancoDeTeste.conexaoAdmin()) {
            UUID estrutural = inserirTemplate(conexao, "template_estrutural", "id_template_estrutural", "ZZUSO Estrutural");
            UUID variavel = inserirTemplate(conexao, "template_variavel", "id_template_variavel", "ZZUSO Variavel");
            try {
                inserirModeloRascunho(conexao, "ZZUSOA", estrutural, variavel);
                inserirModeloRascunho(conexao, "ZZUSOB", estrutural, variavel);
                assertEquals(2, itemPorNome(TipoTemplate.ESTRUTURAL, "ZZUSO Estrutural").quantidadeModelosQueUsam());
                assertEquals(2, itemPorNome(TipoTemplate.VARIAVEL, "ZZUSO Variavel").quantidadeModelosQueUsam());
            } finally {
                try (var st = conexao.createStatement()) {
                    st.executeUpdate("DELETE FROM catalogo.modelo WHERE id_modelo IN ('ZZUSOA', 'ZZUSOB')");
                    st.executeUpdate("DELETE FROM catalogo.template_estrutural WHERE id_template_estrutural = '"
                            + estrutural + "'");
                    st.executeUpdate("DELETE FROM catalogo.template_variavel WHERE id_template_variavel = '"
                            + variavel + "'");
                }
            }
        }
    }

    @Test
    @DisplayName("Template sem uso: nenhum modelo o referencia, então quantidadeModelosQueUsam = 0")
    void templateSemUso() throws SQLException {
        try (var conexao = BancoDeTeste.conexaoAdmin()) {
            UUID estrutural = inserirTemplate(conexao, "template_estrutural", "id_template_estrutural", "ZZSEMUSO Estrutural");
            try {
                assertEquals(0, itemPorNome(TipoTemplate.ESTRUTURAL, "ZZSEMUSO Estrutural").quantidadeModelosQueUsam());
            } finally {
                try (var st = conexao.createStatement()) {
                    st.executeUpdate("DELETE FROM catalogo.template_estrutural WHERE id_template_estrutural = '"
                            + estrutural + "'");
                }
            }
        }
    }

    @Test
    @DisplayName("Indexador 1 no seed: PIX v3 (rascunho) tem posição 1 e Boleto v2 (rascunho) não tem")
    void possuiIndexador1NoSeed() {
        var itens = catalogo.listar(TipoTemplate.ESTRUTURAL, filtro("RASCUNHO", null, "1", "100")).items();
        var porNome = itens.stream().collect(Collectors.toMap(TemplateResumo::nome, TemplateResumo::possuiIndexador1));
        assertEquals(Boolean.TRUE, porNome.get("Estrutura PIX v3 (rascunho)"));
        assertEquals(Boolean.FALSE, porNome.get("Estrutura Boleto v2 (rascunho)"));
    }

    @Test
    @DisplayName("Indexador em template variável: possuiIndexador1 é nulo em todos os itens")
    void indexadorEmTemplateVariavelEhNulo() {
        var itens = catalogo.listar(TipoTemplate.VARIAVEL, filtro(null, null, "1", "100")).items();
        assertTrue(!itens.isEmpty());
        for (var item : itens) {
            assertNull(item.possuiIndexador1(), item.nome());
        }
    }
}
