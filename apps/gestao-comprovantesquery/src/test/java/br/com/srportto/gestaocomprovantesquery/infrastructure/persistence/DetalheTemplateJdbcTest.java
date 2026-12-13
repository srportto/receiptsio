package br.com.srportto.gestaocomprovantesquery.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantesquery.BancoDeTeste;
import br.com.srportto.gestaocomprovantesquery.domain.model.IdTemplate;
import br.com.srportto.gestaocomprovantesquery.domain.model.Situacao;
import br.com.srportto.gestaocomprovantesquery.domain.model.SituacaoTemplate;
import br.com.srportto.gestaocomprovantesquery.domain.model.TipoTemplate;
import br.com.srportto.gestaocomprovantesquery.domain.port.out.CatalogoTemplates;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Detalhe de template (estrutural e variável) contra o seed real, mais órfão criado e removido no teste. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class DetalheTemplateJdbcTest {

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registro) {
        BancoDeTeste.registrar(registro);
    }

    @Autowired
    CatalogoTemplates catalogo;

    private static UUID idEstruturalDoCompPix2() throws SQLException {
        try (var conexao = BancoDeTeste.conexaoAdmin();
                var st = conexao.createStatement();
                var rs = st.executeQuery("SELECT id_template_estrutural FROM catalogo.modelo "
                        + "WHERE id_modelo = 'COMPPIX' AND versao = 2")) {
            rs.next();
            return rs.getObject(1, UUID.class);
        }
    }

    private static UUID inserirOrfao(Connection conexao, String sql) throws SQLException {
        try (var st = conexao.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getObject(1, UUID.class);
        }
    }

    @Test
    @DisplayName("Estrutural do COMPPIX v2: PUBLICADO, campos com ordem 1..9 e modelosQueUsam = [COMPPIX 2 ATIVO]")
    void estruturalDoCompPixDois() throws SQLException {
        UUID id = idEstruturalDoCompPix2();
        var detalhe = catalogo.buscarEstrutural(new IdTemplate(id)).orElseThrow();

        assertEquals(id, detalhe.idTemplate());
        assertEquals(SituacaoTemplate.PUBLICADO, detalhe.situacao());
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9),
                detalhe.campos().stream().map(c -> c.ordem()).toList());
        assertEquals(1, detalhe.modelosQueUsam().size());
        var modelo = detalhe.modelosQueUsam().getFirst();
        assertEquals("COMPPIX", modelo.idModelo());
        assertEquals(2, modelo.versao());
        assertEquals(Situacao.ATIVO, modelo.situacao());
        assertFalse(detalhe.modelosQueUsamTruncado());
    }

    @Test
    @DisplayName("Template órfão (sem modelo) tem modelosQueUsam vazia")
    void orfaoSemModelos() throws SQLException {
        UUID id;
        try (var conexao = BancoDeTeste.conexaoAdmin()) {
            id = inserirOrfao(conexao, "INSERT INTO catalogo.template_estrutural (nome_template) "
                    + "VALUES ('ZZTESTEORFAOESTRUTURAL') RETURNING id_template_estrutural");
            try {
                var detalhe = catalogo.buscarEstrutural(new IdTemplate(id)).orElseThrow();
                assertTrue(detalhe.modelosQueUsam().isEmpty());
                assertTrue(detalhe.campos().isEmpty());
                assertFalse(detalhe.modelosQueUsamTruncado());
            } finally {
                try (Statement st = conexao.createStatement()) {
                    st.executeUpdate("DELETE FROM catalogo.template_estrutural WHERE id_template_estrutural = '"
                            + id + "'");
                }
            }
        }
    }

    @Test
    @DisplayName("Id de template estrutural pedido como variável devolve vazio (404 na API)")
    void idDeOutroTipoEVazio() throws SQLException {
        UUID id = idEstruturalDoCompPix2();
        assertTrue(catalogo.buscarVariavel(new IdTemplate(id)).isEmpty());
    }

    @Test
    @DisplayName("Id inexistente devolve vazio")
    void idInexistente() {
        assertTrue(catalogo.buscarEstrutural(new IdTemplate(UUID.fromString(
                "00000000-0000-7000-8000-000000000000"))).isEmpty());
    }

    @Test
    @DisplayName("Variável do TED v1: campos sem indexador e ordem crescente")
    void variavelComCamposOrdenados() throws SQLException {
        UUID id;
        try (var conexao = BancoDeTeste.conexaoAdmin();
                var st = conexao.createStatement();
                var rs = st.executeQuery("SELECT m.id_template_variavel FROM catalogo.modelo m "
                        + "WHERE m.id_modelo = 'COMPTED' AND m.versao = 1")) {
            rs.next();
            id = rs.getObject(1, UUID.class);
        }
        var detalhe = catalogo.buscarVariavel(new IdTemplate(id)).orElseThrow();
        var ordens = detalhe.campos().stream().map(c -> c.ordem()).toList();
        assertEquals(ordens.stream().sorted().toList(), ordens);
        assertEquals(SituacaoTemplate.PUBLICADO, detalhe.situacao());
    }

    @Test
    @DisplayName("modelosQueUsam: 200 sem truncar; com 201 trunca em 200, na ordem versao DESC (mais nova primeiro)")
    void truncamentoEmDuzentos() throws SQLException {
        try (var conexao = BancoDeTeste.conexaoAdmin()) {
            UUID id = inserirOrfao(conexao, "INSERT INTO catalogo.template_estrutural (nome_template) "
                    + "VALUES ('ZZTESTETRUNCAMENTO') RETURNING id_template_estrutural");
            try {
                inserirModelos(conexao, "TRUNC", 1, 200, id);
                var exatos = catalogo.buscarEstrutural(new IdTemplate(id)).orElseThrow();
                assertEquals(200, exatos.modelosQueUsam().size());
                assertFalse(exatos.modelosQueUsamTruncado());

                inserirModelos(conexao, "TRUNC", 201, 201, id);
                var detalhe = catalogo.buscarEstrutural(new IdTemplate(id)).orElseThrow();
                assertEquals(200, detalhe.modelosQueUsam().size());
                assertTrue(detalhe.modelosQueUsamTruncado());
                assertEquals(201, detalhe.modelosQueUsam().getFirst().versao());
            } finally {
                apagarModelosERascunho(conexao, id);
            }
        }
    }

    @Test
    @DisplayName("modelosQueUsam ordenadas por idModelo asc e, dentro do modelo, versao desc")
    void ordemIdModeloEVersao() throws SQLException {
        try (var conexao = BancoDeTeste.conexaoAdmin()) {
            UUID id = inserirOrfao(conexao, "INSERT INTO catalogo.template_estrutural (nome_template) "
                    + "VALUES ('ZZTESTEORDEMMODELOS') RETURNING id_template_estrutural");
            try {
                inserirModelos(conexao, "TRUNCB", 1, 2, id);
                inserirModelos(conexao, "TRUNCA", 1, 2, id);
                var lidos = catalogo.buscarEstrutural(new IdTemplate(id)).orElseThrow().modelosQueUsam().stream()
                        .map(m -> m.idModelo() + "/" + m.versao()).toList();
                assertEquals(List.of("TRUNCA/2", "TRUNCA/1", "TRUNCB/2", "TRUNCB/1"), lidos);
            } finally {
                apagarModelosERascunho(conexao, id);
            }
        }
    }

    /** Insere modelos RASCUNHO de {@code idModelo} nas versões de {@code de} a {@code ate}, presos ao template. */
    private static void inserirModelos(Connection conexao, String idModelo, int de, int ate, UUID idTemplate)
            throws SQLException {
        try (var st = conexao.createStatement()) {
            st.executeUpdate("INSERT INTO catalogo.modelo (id_modelo, versao, descricao, situacao, id_template_estrutural)"
                    + " SELECT '" + idModelo + "', g, 'teste', 'RASCUNHO', '" + idTemplate + "'"
                    + " FROM generate_series(" + de + ", " + ate + ") g");
        }
    }

    /** Modelos antes do template (FK RESTRICT). */
    private static void apagarModelosERascunho(Connection conexao, UUID idTemplate) throws SQLException {
        try (var st = conexao.createStatement()) {
            st.executeUpdate("DELETE FROM catalogo.modelo WHERE id_template_estrutural = '" + idTemplate + "'");
            st.executeUpdate("DELETE FROM catalogo.template_estrutural WHERE id_template_estrutural = '" + idTemplate + "'");
        }
    }

    @Test
    @DisplayName("EXPLAIN da consulta de modelosQueUsam usa ix_modelo_template_estrutural")
    void explainUsaIndice() throws SQLException {
        UUID id = idEstruturalDoCompPix2();
        // Com poucas linhas o planner tende a preferir seq scan; desligá-lo na sessão torna o índice verificável.
        String sql = "EXPLAIN " + CatalogoTemplatesJdbc.sqlModelosQueUsam(TipoTemplate.ESTRUTURAL)
                .replace(":id", "'" + id + "'");
        var plano = new StringBuilder();
        try (var conexao = BancoDeTeste.conexaoAdmin();
                var st = conexao.createStatement()) {
            st.execute("SET enable_seqscan = off");
            try (var rs = st.executeQuery(sql)) {
                while (rs.next()) {
                    plano.append(rs.getString(1)).append('\n');
                }
            }
        }
        System.out.println("EXPLAIN modelosQueUsam (estrutural):\n" + plano);
        assertTrue(plano.toString().contains("ix_modelo_template_estrutural"), plano.toString());
    }
}
