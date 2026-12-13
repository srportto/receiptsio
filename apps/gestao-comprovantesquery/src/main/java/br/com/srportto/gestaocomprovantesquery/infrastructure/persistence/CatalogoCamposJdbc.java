package br.com.srportto.gestaocomprovantesquery.infrastructure.persistence;

import br.com.srportto.gestaocomprovantesquery.domain.model.CampoResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.FiltroCampos;
import br.com.srportto.gestaocomprovantesquery.domain.model.Pagina;
import br.com.srportto.gestaocomprovantesquery.domain.model.TipoDado;
import br.com.srportto.gestaocomprovantesquery.domain.port.out.CatalogoCampos;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Adaptador de saída da listagem de campos: {@code catalogo.campo} com filtros opcionais, página e {@code count(*)}
 * com o mesmo filtro, na mesma transação somente leitura de {@link LeituraCatalogo}.
 */
@Repository
public class CatalogoCamposJdbc implements CatalogoCampos {

    /**
     * Filtro nome: contém, sem distinguir caixa, com o termo escapado em Java ({@link LeituraCatalogo#escaparLike}). Filtros
     * nulos não restringem: o padrão {@code CAST(:x AS text) IS NULL} deixa a forma do SQL fixa.
     */
    private static final String FILTRO = """
            WHERE (CAST(:nome AS text) IS NULL OR nome_campo ILIKE '%' || :nome || '%' ESCAPE '\\')
              AND (CAST(:tipoDado AS text) IS NULL OR tipo_dado = :tipoDado)
            """;

    /**
     * Ordem determinística, independente da collation do servidor: nome em minúsculas pela ordem de bytes
     * ({@code COLLATE "C"}), depois tipo e id para desempatar.
     */
    private static final String SQL_PAGINA = """
            SELECT id_campo, nome_campo, tipo_dado, descricao_base, data_hora_atualizacao
              FROM catalogo.campo
            """ + FILTRO + """
             ORDER BY lower(nome_campo) COLLATE "C", tipo_dado, id_campo
             LIMIT :limite OFFSET :deslocamento
            """;

    private static final String SQL_TOTAL = "SELECT count(*) FROM catalogo.campo " + FILTRO;

    private final JdbcClient jdbc;
    private final LeituraCatalogo leitura;

    public CatalogoCamposJdbc(JdbcClient jdbc, LeituraCatalogo leitura) {
        this.jdbc = jdbc;
        this.leitura = leitura;
    }

    @Override
    public Pagina<CampoResumo> listar(FiltroCampos filtro) {
        return leitura.ler(() -> {
            var pedido = filtro.pagina();
            String nome = filtro.nome() == null ? null : LeituraCatalogo.escaparLike(filtro.nome());
            String tipoDado = filtro.tipoDado() == null ? null : filtro.tipoDado().name();

            List<CampoResumo> itens = jdbc.sql(SQL_PAGINA)
                    .param("nome", nome)
                    .param("tipoDado", tipoDado)
                    .param("limite", pedido.size())
                    .param("deslocamento", pedido.offset())
                    .query((rs, linha) -> new CampoResumo(
                            rs.getLong("id_campo"),
                            rs.getString("nome_campo"),
                            TipoDado.valueOf(rs.getString("tipo_dado")),
                            rs.getString("descricao_base"),
                            rs.getObject("data_hora_atualizacao", OffsetDateTime.class)))
                    .list();

            long total = jdbc.sql(SQL_TOTAL)
                    .param("nome", nome)
                    .param("tipoDado", tipoDado)
                    .query(Long.class)
                    .single();

            return Pagina.de(itens, pedido, total);
        });
    }
}
