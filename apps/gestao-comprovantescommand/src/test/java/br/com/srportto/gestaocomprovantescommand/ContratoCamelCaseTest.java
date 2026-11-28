package br.com.srportto.gestaocomprovantescommand;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * Requirement "Propriedades JSON em camelCase" (tarefa 7.5): toda propriedade declarada nos schemas do contrato da
 * command, em qualquer profundidade (itens de lista, allOf/oneOf, errors[]), casa com {@code ^[a-z][a-zA-Z0-9]*$}.
 */
class ContratoCamelCaseTest {

    private static final Pattern CAMEL_CASE = Pattern.compile("^[a-z][a-zA-Z0-9]*$");

    @Test
    @DisplayName("Contrato sem snake_case: todas as propriedades dos schemas em camelCase")
    void contratoEmCamelCase() {
        var propriedades = new ArrayList<String>();
        coletar(ContratoOpenApi.documento().path("components").path("schemas"), "schemas", propriedades);
        assertTrue(propriedades.size() > 40, "percorreu poucas propriedades: " + propriedades.size());
        List<String> foraDoPadrao = propriedades.stream()
                .filter(caminho -> !CAMEL_CASE.matcher(caminho.substring(caminho.lastIndexOf('.') + 1)).matches())
                .toList();
        assertEquals(List.of(), foraDoPadrao);
    }

    /** Toda chave de qualquer objeto {@code properties}, com o caminho para a mensagem de falha. */
    private static void coletar(JsonNode no, String caminho, List<String> propriedades) {
        if (no.isArray()) {
            for (int i = 0; i < no.size(); i++) {
                coletar(no.get(i), caminho + "[" + i + "]", propriedades);
            }
            return;
        }
        if (!no.isObject()) {
            return;
        }
        for (Map.Entry<String, JsonNode> filho : no.properties()) {
            if (filho.getKey().equals("properties") && filho.getValue().isObject()) {
                for (Map.Entry<String, JsonNode> propriedade : filho.getValue().properties()) {
                    propriedades.add(caminho + "." + propriedade.getKey());
                    coletar(propriedade.getValue(), caminho + "." + propriedade.getKey(), propriedades);
                }
            } else if (!filho.getKey().equals("example") && !filho.getKey().equals("examples")) {
                coletar(filho.getValue(), caminho + "." + filho.getKey(), propriedades);
            }
        }
    }
}
