package br.com.srportto.gestaocomprovantescommand.infrastructure.config;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.type.LogicalType;

/**
 * Desserialização estrita do corpo das requisições (design D7): o que não está no contrato é rejeitado com 400 em vez
 * de ser ignorado ou convertido em silêncio.
 *
 * <ul>
 *   <li>propriedade desconhecida (inclusive {@code situacao} e nomes em snake_case) falha;</li>
 *   <li>sem coerção de escalares: {@code "1"} não vira número, {@code 1} não vira texto nem booleano;</li>
 *   <li>número com fração não vira inteiro; número não vira enum; {@code null} não vira primitivo;</li>
 *   <li>chave JSON repetida e conteúdo depois do objeto raiz falham.</li>
 * </ul>
 */
@Configuration
public class JacksonEstritoConfig {

    @Bean
    JsonMapperBuilderCustomizer jacksonEstrito() {
        return construtor -> construtor
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,
                        DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES,
                        DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
                .enable(EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
                .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
                // ALLOW_COERCION_OF_SCALARS não cobre o destino texto: número e booleano virariam String sem isto
                .withCoercionConfig(LogicalType.Textual, texto -> texto
                        .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                        .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                        .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail));
    }
}
