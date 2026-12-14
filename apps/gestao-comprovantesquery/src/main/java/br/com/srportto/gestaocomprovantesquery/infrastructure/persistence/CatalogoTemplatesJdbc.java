package br.com.srportto.gestaocomprovantesquery.infrastructure.persistence;

import br.com.srportto.gestaocomprovantesquery.domain.model.CampoEstrutural;
import br.com.srportto.gestaocomprovantesquery.domain.model.CampoVariavel;
import br.com.srportto.gestaocomprovantesquery.domain.model.FiltroTemplates;
import br.com.srportto.gestaocomprovantesquery.domain.model.IdTemplate;
import br.com.srportto.gestaocomprovantesquery.domain.model.ModeloReferencia;
import br.com.srportto.gestaocomprovantesquery.domain.model.Pagina;
import br.com.srportto.gestaocomprovantesquery.domain.model.Situacao;
import br.com.srportto.gestaocomprovantesquery.domain.model.SituacaoTemplate;
import br.com.srportto.gestaocomprovantesquery.domain.model.TemplateDetalhe;
import br.com.srportto.gestaocomprovantesquery.domain.model.TemplateResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.TipoTemplate;
import br.com.srportto.gestaocomprovantesquery.domain.port.out.CatalogoTemplates;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Adaptador de saída dos templates (estrutural e variável). Os nomes de tabela e de coluna vêm de constantes por
 * tipo ({@link Tabela}), nunca de entrada do usuário; todo valor do usuário é parâmetro. Listagem, detalhe e
 * modelos de cada chamada rodam numa única transação somente leitura de {@link LeituraCatalogo}.
 */
@Repository
public class CatalogoTemplatesJdbc implements CatalogoTemplates {

    /** Tabelas de um tipo de template: cabeçalho, associação de campos e a coluna de id (igual nas duas). */
    private record Tabela(String template, String associacao, String coluna) {

        static final Tabela ESTRUTURAL = new Tabela("catalogo.template_estrutural",
                "catalogo.template_estrutural_campo", "id_template_estrutural");
        static final Tabela VARIAVEL = new Tabela("catalogo.template_variavel",
                "catalogo.template_variavel_campo", "id_template_variavel");
    }

    /** SQL de um tipo de template, montado uma vez a partir das constantes de {@link Tabela}. */
    private record Consultas(String pagina, String total, String cabecalho, String campos, String modelos) {

        /** Indexador 1 da linha da página (alias p): existe só no estrutural. */
        private static final String INDEXADOR_1_ESTRUTURAL = "EXISTS (SELECT 1 FROM catalogo.template_estrutural_campo e"
                + " WHERE e.id_template_estrutural = p.id_template AND e.posicao_indexador = 1)";
        private static final String INDEXADOR_1_VARIAVEL = "CAST(NULL AS boolean)";

        static Consultas de(Tabela t, String colunaIndexador, String indexador1) {
            String id = t.coluna();
            String filtro = """
                     WHERE (CAST(:situacao AS text) IS NULL OR t.situacao = :situacao)
                       AND (CAST(:nome AS text) IS NULL OR t.nome_template ILIKE '%' || :nome || '%' ESCAPE '\\')
                    """;
            // Paginação primeiro, subconsultas depois: a derivada com LIMIT impede que as contagens rodem para
            // todas as linhas que casam o filtro. Ordem determinística: nome em minúsculas pela ordem de bytes.
            String pagina = "SELECT p.id_template, p.nome_template, p.descricao, p.situacao, p.data_hora_atualizacao,"
                    + " (SELECT count(*) FROM " + t.associacao() + " c WHERE c." + id + " = p.id_template)"
                    + " AS quantidade_campos,"
                    + " (SELECT count(*) FROM catalogo.modelo m WHERE m." + id + " = p.id_template)"
                    + " AS quantidade_modelos_que_usam,"
                    + " " + indexador1 + " AS possui_indexador_1"
                    + " FROM (SELECT t." + id + " AS id_template, t.nome_template, t.descricao, t.situacao,"
                    + " t.data_hora_atualizacao"
                    + " FROM " + t.template() + " t" + filtro
                    + " ORDER BY lower(t.nome_template) COLLATE \"C\", t." + id
                    + " LIMIT :limite OFFSET :deslocamento) p"
                    + " ORDER BY lower(p.nome_template) COLLATE \"C\", p.id_template";
            String total = "SELECT count(*) FROM " + t.template() + " t" + filtro;
            String cabecalho = "SELECT nome_template, descricao, situacao, data_hora_criacao, data_hora_atualizacao"
                    + " FROM " + t.template() + " WHERE " + id + " = :id";
            String campos = "SELECT c.id_campo, c.nome_campo, c.tipo_dado, a.ordem, a.aceita_nulo_vazio, "
                    + colunaIndexador + "a.descricao_campo_template, c.descricao_base,"
                    + " COALESCE(a.descricao_campo_template, c.descricao_base) AS descricao_efetiva"
                    + " FROM " + t.associacao() + " a JOIN catalogo.campo c ON c.id_campo = a.id_campo"
                    + " WHERE a." + id + " = :id ORDER BY a.ordem";
            // Limite + 1: se vier um a mais que o teto, o detalhe marca o truncamento (TemplateDetalhe.de).
            String modelos = "SELECT id_modelo, versao, situacao FROM catalogo.modelo WHERE " + id + " = :id"
                    + " ORDER BY id_modelo COLLATE \"C\", versao DESC LIMIT " + (TemplateDetalhe.LIMITE_MODELOS_QUE_USAM + 1);
            return new Consultas(pagina, total, cabecalho, campos, modelos);
        }
    }

    private static final Consultas ESTRUTURAL = Consultas.de(Tabela.ESTRUTURAL, "a.posicao_indexador, ",
            Consultas.INDEXADOR_1_ESTRUTURAL);
    private static final Consultas VARIAVEL = Consultas.de(Tabela.VARIAVEL, "", Consultas.INDEXADOR_1_VARIAVEL);

    /** Cabeçalho do template, lido antes dos campos: ausente significa id inexistente ou de outro tipo. */
    private record Cabecalho(String nome, String descricao, SituacaoTemplate situacao, OffsetDateTime criacao,
            OffsetDateTime atualizacao) {
    }

    private final JdbcClient jdbc;
    private final LeituraCatalogo leitura;

    public CatalogoTemplatesJdbc(JdbcClient jdbc, LeituraCatalogo leitura) {
        this.jdbc = jdbc;
        this.leitura = leitura;
    }

    @Override
    public Pagina<TemplateResumo> listar(TipoTemplate tipo, FiltroTemplates filtro) {
        var sql = consultasDe(tipo);
        return leitura.ler(() -> {
            var pedido = filtro.pagina();
            String situacao = filtro.situacao() == null ? null : filtro.situacao().name();
            String nome = filtro.nome() == null ? null : LeituraCatalogo.escaparLike(filtro.nome());

            List<TemplateResumo> itens = jdbc.sql(sql.pagina())
                    .param("situacao", situacao)
                    .param("nome", nome)
                    .param("limite", pedido.size())
                    .param("deslocamento", pedido.offset())
                    .query((rs, linha) -> new TemplateResumo(
                            rs.getObject("id_template", UUID.class),
                            rs.getString("nome_template"),
                            rs.getString("descricao"),
                            SituacaoTemplate.valueOf(rs.getString("situacao")),
                            rs.getInt("quantidade_campos"),
                            rs.getInt("quantidade_modelos_que_usam"),
                            // getObject preserva o nulo dos templates variáveis (getBoolean o converteria em false)
                            rs.getObject("possui_indexador_1", Boolean.class),
                            rs.getObject("data_hora_atualizacao", OffsetDateTime.class)))
                    .list();

            long total = jdbc.sql(sql.total())
                    .param("situacao", situacao)
                    .param("nome", nome)
                    .query(Long.class)
                    .single();

            return Pagina.de(itens, pedido, total);
        });
    }

    @Override
    public Optional<TemplateDetalhe<CampoEstrutural>> buscarEstrutural(IdTemplate id) {
        return leitura.ler(() -> detalhe(ESTRUTURAL, id, (rs, linha) -> new CampoEstrutural(
                rs.getLong("id_campo"),
                rs.getString("nome_campo"),
                rs.getString("tipo_dado"),
                rs.getInt("ordem"),
                rs.getBoolean("aceita_nulo_vazio"),
                rs.getObject("posicao_indexador", Integer.class),
                rs.getString("descricao_campo_template"),
                rs.getString("descricao_base"),
                rs.getString("descricao_efetiva"))));
    }

    @Override
    public Optional<TemplateDetalhe<CampoVariavel>> buscarVariavel(IdTemplate id) {
        return leitura.ler(() -> detalhe(VARIAVEL, id, (rs, linha) -> new CampoVariavel(
                rs.getLong("id_campo"),
                rs.getString("nome_campo"),
                rs.getString("tipo_dado"),
                rs.getInt("ordem"),
                rs.getBoolean("aceita_nulo_vazio"),
                rs.getString("descricao_campo_template"),
                rs.getString("descricao_base"),
                rs.getString("descricao_efetiva"))));
    }

    /** Consulta de modelos que usam o template (com LIMITE + 1 linhas); exposta ao teste de EXPLAIN. */
    static String sqlModelosQueUsam(TipoTemplate tipo) {
        return consultasDe(tipo).modelos();
    }

    /** Consulta da página da listagem (com parâmetros nomeados); exposta ao teste de EXPLAIN. */
    static String sqlListagem(TipoTemplate tipo) {
        return consultasDe(tipo).pagina();
    }

    private static Consultas consultasDe(TipoTemplate tipo) {
        return switch (tipo) {
            case ESTRUTURAL -> ESTRUTURAL;
            case VARIAVEL -> VARIAVEL;
        };
    }

    /** Cabeçalho, campos e modelos do template, na transação da leitura. Vazio se o id não existe neste tipo. */
    private <C> Optional<TemplateDetalhe<C>> detalhe(Consultas sql, IdTemplate id, RowMapper<C> mapeamentoCampo) {
        Optional<Cabecalho> cabecalho = jdbc.sql(sql.cabecalho())
                .param("id", id.valor())
                .query((rs, linha) -> new Cabecalho(
                        rs.getString("nome_template"),
                        rs.getString("descricao"),
                        SituacaoTemplate.valueOf(rs.getString("situacao")),
                        rs.getObject("data_hora_criacao", OffsetDateTime.class),
                        rs.getObject("data_hora_atualizacao", OffsetDateTime.class)))
                .optional();
        if (cabecalho.isEmpty()) {
            return Optional.empty();
        }

        List<C> campos = jdbc.sql(sql.campos()).param("id", id.valor()).query(mapeamentoCampo).list();
        List<ModeloReferencia> modelos = jdbc.sql(sql.modelos())
                .param("id", id.valor())
                .query((rs, linha) -> new ModeloReferencia(
                        rs.getString("id_modelo"),
                        rs.getInt("versao"),
                        Situacao.valueOf(rs.getString("situacao"))))
                .list();

        var c = cabecalho.get();
        return Optional.of(TemplateDetalhe.de(id.valor(), c.nome(), c.descricao(), c.situacao(), c.criacao(),
                c.atualizacao(), campos, modelos));
    }
}
