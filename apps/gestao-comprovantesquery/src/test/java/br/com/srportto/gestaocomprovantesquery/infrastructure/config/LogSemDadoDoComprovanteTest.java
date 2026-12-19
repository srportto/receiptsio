package br.com.srportto.gestaocomprovantesquery.infrastructure.config;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * O detalhe do erro do PostgreSQL traz trechos da linha (ex.: o JSON de {@code valores}). A URL do datasource precisa
 * desligar esse detalhe no driver para que o log não carregue dado de comprovante.
 */
class LogSemDadoDoComprovanteTest {

    @Test
    @DisplayName("A URL do datasource em application.yml desliga o detalhe de erro do servidor (logServerErrorDetail=false)")
    void urlDesligaDetalheDoErro() throws Exception {
        JsonNode configuracao;
        try (InputStream entrada = new ClassPathResource("application.yml").getInputStream()) {
            configuracao = YAMLMapper.builder().build().readTree(entrada);
        }
        String url = configuracao.path("spring").path("datasource").path("url").asString();

        assertTrue(url.contains("?logServerErrorDetail=false"), url);
    }
}
