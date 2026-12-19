package br.com.srportto.gestaocomprovantesquery.domain.model;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * Item autossuficiente da listagem de comprovantes (D10): não precisa de outra consulta para ser exibido.
 * Os nomes dos componentes são os do contrato ({@code openapi.yaml}) e são serializados diretamente.
 *
 * @param indexadores posições com filtro na emissão ("1" a "5") como chave e o texto do campo como valor;
 *     só aparecem as posições definidas pelo modelo
 * @param valores valores completos na mesma forma de dados enviada na emissão (TEXTO como texto, INTEIRO como
 *     inteiro JSON, DECIMAL como texto decimal exato, DATA_HORA ISO 8601 com fuso etc.)
 * @param dataHoraEmissao instante da emissão; critério da ordenação fixa da listagem
 */
public record ComprovanteResumo(UUID idComprovante, String idModelo, int versao,
        Map<String, String> indexadores, Map<String, Object> valores, OffsetDateTime dataHoraEmissao) {
}