package br.com.srportto.gestaocomprovantesquery.infrastructure.persistence;

import br.com.srportto.gestaocomprovantesquery.domain.model.ComprovanteResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.ConsultaComprovantes;
import br.com.srportto.gestaocomprovantesquery.domain.model.Pagina;
import br.com.srportto.gestaocomprovantesquery.domain.port.out.Comprovantes;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Adaptador JDBC dos comprovantes emitidos (schema {@code comprovantes}). Filtros são contenção de jsonb
 * ({@code @>}) sobre as posições pedidas (D3: igualdade de texto exata), combinados por E; a ordem é fixa
 * {@code data_hora_emissao DESC} com desempate {@code id_comprovante DESC} (D10), que é a do índice btree
 * {@code ix_comprovante_emissao_desc}. A página e o {@code count(*)} rodam numa única transação somente
 * leitura de {@link LeituraCatalogo}. Todo valor do usuário é parâmetro; nenhum nome de tabela ou coluna
 * vem de entrada.
 */
@Repository
public class ComprovantesJdbc implements Comprovantes {

    /**
     * Sem naming strategy: as chaves dos valores são os nomes como gravados no jsonb da emissão. Floats viram
     * BigDecimal para não perder precisão na leitura.
     */
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .build();

    private final JdbcClient jdbc;
    private final LeituraCatalogo leitura;

    public ComprovantesJdbc(JdbcClient jdbc, LeituraCatalogo leitura) {
        this.jdbc = jdbc;
        this.leitura = leitura;
    }

    @Override
    public Pagina<ComprovanteResumo> listar(ConsultaComprovantes consulta) {
        // Posições com filtro na consulta, na ordem 1 a 5; as demais não restringem
        List<Integer> posicoes = IntStream.rangeClosed(1, 5)
                .filter(posicao -> consulta.indexadores().get(posicao - 1) != null)
                .boxed()
                .toList();

        return leitura.ler(() -> {
            var pedido = consulta.pagina();
            List<ComprovanteResumo> itens = comFiltros(jdbc.sql(sqlPagina(posicoes)), posicoes, consulta)
                    .param("limite", pedido.size())
                    .param("deslocamento", pedido.offset())
                    .query((rs, linha) -> mapear(rs))
                    .list();

            long total = comFiltros(jdbc.sql(sqlTotal(posicoes)), posicoes, consulta)
                    .query(Long.class)
                    .single();

            return Pagina.de(itens, pedido, total);
        });
    }

    /**
     * Liga os parâmetros de filtro do SQL: só as posições presentes (JdbcClient recusa parâmetro fora do SQL).
     * O valor é a contenção jsonb de uma posição só: {@code {"<posição>": "<valor>"}}.
     */
    private static JdbcClient.StatementSpec comFiltros(JdbcClient.StatementSpec consulta, List<Integer> posicoes,
            ConsultaComprovantes filtros) {
        for (int posicao : posicoes) {
            String valor = filtros.indexadores().get(posicao - 1);
            consulta = consulta.param("f" + posicao,
                    JSON.writeValueAsString(Map.of(String.valueOf(posicao), valor)));
        }
        return consulta;
    }

    /** Consulta da página da listagem (com parâmetros nomeados); exposta ao teste de EXPLAIN. */
    static String sqlPagina(List<Integer> posicoes) {
        return "SELECT id_comprovante, id_modelo, versao, indexadores, valores, data_hora_emissao"
                + " FROM comprovantes.comprovante" + where(posicoes)
                + " ORDER BY data_hora_emissao DESC, id_comprovante DESC"
                + " LIMIT :limite OFFSET :deslocamento";
    }

    /** Consulta do total da listagem (com parâmetros nomeados); exposta ao teste de EXPLAIN. */
    static String sqlTotal(List<Integer> posicoes) {
        return "SELECT count(*) FROM comprovantes.comprovante" + where(posicoes);
    }

    /** Contenção {@code @>} por posição presente, combinada por E; string vazia quando não há filtro. */
    private static String where(List<Integer> posicoes) {
        if (posicoes.isEmpty()) {
            return "";
        }
        String condicoes = posicoes.stream()
                .map(posicao -> "indexadores @> CAST(:f" + posicao + " AS jsonb)")
                .reduce((a, b) -> a + " AND " + b)
                .orElseThrow();
        return " WHERE " + condicoes;
    }

    /** Linha do banco em item autossuficiente: snake_case vira os nomes do contrato (regra da camada). */
    private static ComprovanteResumo mapear(ResultSet rs) throws SQLException {
        return new ComprovanteResumo(
                rs.getObject("id_comprovante", UUID.class),
                rs.getString("id_modelo"),
                rs.getInt("versao"),
                indexadores(rs.getString("indexadores")),
                valores(rs.getString("valores")),
                rs.getObject("data_hora_emissao", OffsetDateTime.class));
    }

    /** Indexadores: posições "1" a "5" como chave e o texto do campo como valor, na ordem do jsonb. */
    private static Map<String, String> indexadores(String json) {
        Map<String, String> mapa = new LinkedHashMap<>();
        JSON.readTree(json).properties().forEach(
                entrada -> mapa.put(entrada.getKey(), entrada.getValue().asString()));
        return Collections.unmodifiableMap(mapa);
    }

    /**
     * Valores na forma da emissão (Q1), na ordem do jsonb. A desserialização genérica cobre todo JSON: inteiro cabe
     * em int, long ou BigInteger conforme o tamanho, sem falhar fora de 64 bits (linha gravada antes da validação de
     * faixa); decimais viram BigDecimal, sem perder precisão; nulos continuam presentes no mapa.
     */
    private static Map<String, Object> valores(String json) {
        Map<String, Object> mapa = JSON.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() { });
        return Collections.unmodifiableMap(mapa);
    }
}