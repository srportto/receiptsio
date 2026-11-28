package br.com.srportto.gestaocomprovantesquery.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantesquery.domain.model.CampoEstrutural;
import br.com.srportto.gestaocomprovantesquery.domain.model.CampoVariavel;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Leitura do jsonb da view {@code vw_modelo_completo}: propriedade desconhecida é ignorada (a view pode crescer),
 * mas campo obrigatório ausente ou nulo falha alto em vez de virar 0/false em silêncio.
 */
class LeituraCamposJsonbTest {

    private static final String ESTRUTURAL = "{\"id_campo\":12,\"nome_campo\":\"linha_digitavel\",\"tipo_dado\":\"TEXTO\","
            + "\"ordem\":1,\"aceita_nulo_vazio\":false,\"posicao_indexador\":2,\"descricao_campo_template\":null,"
            + "\"descricao_base\":\"Linha\",\"descricao_efetiva\":\"Linha\",\"coluna_nova_da_view\":\"x\"}";

    private static final String VARIAVEL = "{\"id_campo\":7,\"nome_campo\":\"obs\",\"tipo_dado\":\"TEXTO\","
            + "\"ordem\":2,\"aceita_nulo_vazio\":true,\"descricao_campo_template\":\"Obs\","
            + "\"descricao_base\":null,\"descricao_efetiva\":\"Obs\"}";

    /** Remove a propriedade (com a vírgula que a segue ou antecede) do objeto JSON. */
    private static String sem(String json, String propriedade) {
        String semCampo = json.replaceAll("\"" + propriedade + "\":(\"[^\"]*\"|[^,}]*),?", "");
        return semCampo.replace(",}", "}");
    }

    private static String comNulo(String json, String propriedade) {
        return json.replaceAll("\"" + propriedade + "\":(\"[^\"]*\"|[^,}]*)", "\"" + propriedade + "\":null");
    }

    @Test
    @DisplayName("JSON completo é lido, ignorando propriedade desconhecida")
    void completo() {
        var campos = CatalogoModelosJdbc.lerCamposEstruturais("[" + ESTRUTURAL + "]");
        assertEquals(List.of(new CampoEstrutural(12, "linha_digitavel", "TEXTO", 1, false, 2, null, "Linha", "Linha")),
                campos);
        assertEquals(List.of(new CampoVariavel(7, "obs", "TEXTO", 2, true, "Obs", null, "Obs")),
                CatalogoModelosJdbc.lerCamposVariaveis("[" + VARIAVEL + "]"));
    }

    @Test
    @DisplayName("Sem aceita_nulo_vazio: falha alto (vira 500), não assume false")
    void semAceitaNuloVazio() {
        var erro = assertThrows(RuntimeException.class,
                () -> CatalogoModelosJdbc.lerCamposEstruturais("[" + sem(ESTRUTURAL, "aceita_nulo_vazio") + "]"));
        assertTrue(erro.getMessage().contains("aceita_nulo_vazio"), erro.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"id_campo", "nome_campo", "tipo_dado", "ordem", "aceita_nulo_vazio"})
    @DisplayName("Campo obrigatório ausente ou nulo falha alto, nos dois tipos de campo")
    void obrigatorios(String propriedade) {
        assertThrows(RuntimeException.class,
                () -> CatalogoModelosJdbc.lerCamposEstruturais("[" + sem(ESTRUTURAL, propriedade) + "]"));
        assertThrows(RuntimeException.class,
                () -> CatalogoModelosJdbc.lerCamposEstruturais("[" + comNulo(ESTRUTURAL, propriedade) + "]"));
        assertThrows(RuntimeException.class,
                () -> CatalogoModelosJdbc.lerCamposVariaveis("[" + sem(VARIAVEL, propriedade) + "]"));
        assertThrows(RuntimeException.class,
                () -> CatalogoModelosJdbc.lerCamposVariaveis("[" + comNulo(VARIAVEL, propriedade) + "]"));
    }

    @Test
    @DisplayName("Campos anuláveis do contrato (indexador e descrições) aceitam ausência e nulo")
    void anulaveis() {
        String json = ESTRUTURAL;
        for (String anulavel : List.of("posicao_indexador", "descricao_campo_template", "descricao_base")) {
            json = sem(json, anulavel);
        }
        json = comNulo(json, "descricao_efetiva");
        var campo = CatalogoModelosJdbc.lerCamposEstruturais("[" + json + "]").getFirst();
        assertNull(campo.posicaoIndexador());
        assertNull(campo.descricaoCampoTemplate());
        assertNull(campo.descricaoBase());
        assertNull(campo.descricaoEfetiva());
        assertEquals(12, campo.idCampo());
    }
}
