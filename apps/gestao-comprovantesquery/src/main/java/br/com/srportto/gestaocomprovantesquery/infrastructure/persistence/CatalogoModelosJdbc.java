package br.com.srportto.gestaocomprovantesquery.infrastructure.persistence;

import br.com.srportto.gestaocomprovantesquery.domain.model.CampoEstrutural;
import br.com.srportto.gestaocomprovantesquery.domain.model.CampoVariavel;
import br.com.srportto.gestaocomprovantesquery.domain.model.ChaveModelo;
import br.com.srportto.gestaocomprovantesquery.domain.model.ConsultaModelos;
import br.com.srportto.gestaocomprovantesquery.domain.model.ModeloDetalhe;
import br.com.srportto.gestaocomprovantesquery.domain.model.ModeloResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.Pagina;
import br.com.srportto.gestaocomprovantesquery.domain.model.Situacao;
import br.com.srportto.gestaocomprovantesquery.domain.model.SituacaoTemplate;
import br.com.srportto.gestaocomprovantesquery.domain.model.TemplateEstrutural;
import br.com.srportto.gestaocomprovantesquery.domain.model.TemplateVariavel;
import br.com.srportto.gestaocomprovantesquery.domain.port.out.CatalogoModelos;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.json.JsonMapper;

/**
 * Adaptador de saída: lê o catálogo no PostgreSQL com SQL explícito, sempre em transação somente leitura.
 *
 * <ul>
 *   <li>Listagem: {@code catalogo.modelo}, filtros opcionais com a forma do SQL fixa (todo valor é parâmetro) e
 *       {@code count(*)} com o mesmo filtro, na mesma transação.</li>
 *   <li>Detalhe: {@code catalogo.vw_modelo_completo}, que já entrega os campos ordenados e sem duplicação.</li>
 * </ul>
 *
 * <p>As falhas de banco são traduzidas por {@link LeituraCatalogo} (indisponibilidade e credencial recusada).
 */
@Repository
public class CatalogoModelosJdbc implements CatalogoModelos {

    private static final String FILTRO = """
            WHERE (CAST(:situacao AS text) IS NULL OR situacao = :situacao)
              AND (CAST(:idModelo AS text) IS NULL OR id_modelo = :idModelo)
              AND (CAST(:versao AS integer) IS NULL OR versao = :versao)
            """;

    private static final String SQL_PAGINA = """
            SELECT id_modelo, versao, descricao, situacao, data_hora_atualizacao
              FROM catalogo.modelo
            """ + FILTRO + """
             ORDER BY id_modelo, versao DESC
             LIMIT :limite OFFSET :deslocamento
            """;

    private static final String SQL_TOTAL = "SELECT count(*) FROM catalogo.modelo " + FILTRO;

    private static final String SQL_DETALHE = """
            SELECT v.id_modelo, v.versao, v.descricao, v.situacao,
                   m.data_hora_criacao, m.data_hora_atualizacao,
                   v.id_template_estrutural, v.nome_template_estrutural,
                   v.id_template_variavel, v.nome_template_variavel,
                   v.campos_estruturais::text AS campos_estruturais,
                   v.campos_variaveis::text AS campos_variaveis,
                   v.situacao_template_estrutural, v.situacao_template_variavel
              FROM catalogo.vw_modelo_completo v
              JOIN catalogo.modelo m ON m.id_modelo = v.id_modelo AND m.versao = v.versao
             WHERE v.id_modelo = :idModelo AND v.versao = :versao
            """;

    /**
     * O jsonb da view usa snake_case e pode ganhar campos novos sem quebrar a leitura (propriedade desconhecida é
     * ignorada). Campo obrigatório ausente ou nulo NÃO vira 0/false: os registros de leitura têm tipos anuláveis e
     * a conversão para o domínio exige cada obrigatório (ver {@link CampoEstruturalJson}).
     */
    private static final JsonMapper JSON = JsonMapper.builder()
            .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private final JdbcClient jdbc;
    private final LeituraCatalogo leitura;

    public CatalogoModelosJdbc(JdbcClient jdbc, LeituraCatalogo leitura) {
        this.jdbc = jdbc;
        this.leitura = leitura;
    }

    @Override
    public Pagina<ModeloResumo> listar(ConsultaModelos consulta) {
        return leitura.ler(() -> {
            var pedido = consulta.pagina();
            String situacao = consulta.situacao() == null ? null : consulta.situacao().name();

            List<ModeloResumo> itens = jdbc.sql(SQL_PAGINA)
                    .param("situacao", situacao)
                    .param("idModelo", consulta.idModelo())
                    .param("versao", consulta.versao())
                    .param("limite", pedido.size())
                    .param("deslocamento", pedido.offset())
                    .query((rs, linha) -> new ModeloResumo(
                            rs.getString("id_modelo"),
                            rs.getInt("versao"),
                            rs.getString("descricao"),
                            Situacao.valueOf(rs.getString("situacao")),
                            rs.getObject("data_hora_atualizacao", OffsetDateTime.class)))
                    .list();

            long total = jdbc.sql(SQL_TOTAL)
                    .param("situacao", situacao)
                    .param("idModelo", consulta.idModelo())
                    .param("versao", consulta.versao())
                    .query(Long.class)
                    .single();

            return Pagina.de(itens, pedido, total);
        });
    }

    @Override
    public Optional<ModeloDetalhe> buscar(ChaveModelo chave) {
        return leitura.ler(() -> jdbc.sql(SQL_DETALHE)
                .param("idModelo", chave.idModelo())
                .param("versao", chave.versao())
                .query((rs, linha) -> new ModeloDetalhe(
                        rs.getString("id_modelo"),
                        rs.getInt("versao"),
                        rs.getString("descricao"),
                        Situacao.valueOf(rs.getString("situacao")),
                        rs.getObject("data_hora_criacao", OffsetDateTime.class),
                        rs.getObject("data_hora_atualizacao", OffsetDateTime.class),
                        lerTemplateEstrutural(rs),
                        lerTemplateVariavel(rs)))
                .optional());
    }

    /**
     * Modelo RASCUNHO pode ainda não ter o template (FK nula; a view usa LEFT JOIN): sem id, o template é nulo.
     * Com id, nome e situação são obrigatórios (mesmo rigor do jsonb: ausente falha alto e vira 500).
     */
    private static TemplateEstrutural lerTemplateEstrutural(ResultSet rs) throws SQLException {
        UUID id = rs.getObject("id_template_estrutural", UUID.class);
        if (id == null) {
            return null;
        }
        return new TemplateEstrutural(id,
                exigirColuna(rs.getString("nome_template_estrutural"), "nome_template_estrutural"),
                SituacaoTemplate.valueOf(
                        exigirColuna(rs.getString("situacao_template_estrutural"), "situacao_template_estrutural")),
                lerCamposEstruturais(rs.getString("campos_estruturais")));
    }

    /** Mesmo critério de {@link #lerTemplateEstrutural(ResultSet)} para o template variável. */
    private static TemplateVariavel lerTemplateVariavel(ResultSet rs) throws SQLException {
        UUID id = rs.getObject("id_template_variavel", UUID.class);
        if (id == null) {
            return null;
        }
        return new TemplateVariavel(id,
                exigirColuna(rs.getString("nome_template_variavel"), "nome_template_variavel"),
                SituacaoTemplate.valueOf(
                        exigirColuna(rs.getString("situacao_template_variavel"), "situacao_template_variavel")),
                lerCamposVariaveis(rs.getString("campos_variaveis")));
    }

    /** Coluna obrigatória quando o template existe: nula indica view quebrada e falha alto (vira 500). */
    private static String exigirColuna(String valor, String coluna) {
        if (valor == null) {
            throw new IllegalStateException("vw_modelo_completo sem a coluna obrigatória " + coluna);
        }
        return valor;
    }

    static List<CampoEstrutural> lerCamposEstruturais(String json) {
        List<CampoEstruturalJson> campos = JSON.readerForListOf(CampoEstruturalJson.class).readValue(json);
        return campos.stream().map(CampoEstruturalJson::paraDominio).toList();
    }

    static List<CampoVariavel> lerCamposVariaveis(String json) {
        List<CampoVariavelJson> campos = JSON.readerForListOf(CampoVariavelJson.class).readValue(json);
        return campos.stream().map(CampoVariavelJson::paraDominio).toList();
    }

    /** Valor obrigatório do jsonb: ausente ou nulo é dado corrompido/contrato quebrado e falha alto (vira 500). */
    private static <T> T exigir(T valor, String propriedade) {
        if (valor == null) {
            throw new IllegalStateException("jsonb de vw_modelo_completo sem a propriedade obrigatória " + propriedade);
        }
        return valor;
    }

    /** Campo estrutural como vem do jsonb; anuláveis no contrato: posicao_indexador e as três descrições. */
    private record CampoEstruturalJson(Long idCampo, String nomeCampo, String tipoDado, Integer ordem,
            Boolean aceitaNuloVazio, Integer posicaoIndexador, String descricaoCampoTemplate, String descricaoBase,
            String descricaoEfetiva) {

        CampoEstrutural paraDominio() {
            return new CampoEstrutural(exigir(idCampo, "id_campo"), exigir(nomeCampo, "nome_campo"),
                    exigir(tipoDado, "tipo_dado"), exigir(ordem, "ordem"),
                    exigir(aceitaNuloVazio, "aceita_nulo_vazio"), posicaoIndexador, descricaoCampoTemplate,
                    descricaoBase, descricaoEfetiva);
        }
    }

    /** Campo variável como vem do jsonb; anuláveis no contrato: as três descrições. */
    private record CampoVariavelJson(Long idCampo, String nomeCampo, String tipoDado, Integer ordem,
            Boolean aceitaNuloVazio, String descricaoCampoTemplate, String descricaoBase, String descricaoEfetiva) {

        CampoVariavel paraDominio() {
            return new CampoVariavel(exigir(idCampo, "id_campo"), exigir(nomeCampo, "nome_campo"),
                    exigir(tipoDado, "tipo_dado"), exigir(ordem, "ordem"),
                    exigir(aceitaNuloVazio, "aceita_nulo_vazio"), descricaoCampoTemplate, descricaoBase,
                    descricaoEfetiva);
        }
    }

}
