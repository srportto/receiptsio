package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.com.srportto.gestaocomprovantescommand.infrastructure.persistence.Admin;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Requirement "Validação e limites de entrada": todos os erros de uma requisição num único 400. Propriedade
 * desconhecida ou tipo errado não podem esconder os erros de valor dos campos conhecidos (e vice-versa).
 */
class ErrosJuntosApiTest extends ApiTest {

    private static Set<String> conjunto(java.util.List<String> parametros) {
        assertEquals(parametros.size(), new TreeSet<>(parametros).size(), "parâmetro repetido: " + parametros);
        return new TreeSet<>(parametros);
    }

    @Test
    @DisplayName("POST /modelos com idModelo inválido, versão 0 e situacao: os três erros juntos, nada gravado")
    void criarModelo() {
        var resposta = api.post("/modelos", "{\"idModelo\":\"comp pix\",\"versao\":0,"
                + "\"descricao\":\"Vários erros juntos\",\"situacao\":\"ATIVO\"}", comChave()).status(400);
        assertEquals(Set.of("idModelo", "versao", "situacao"), conjunto(resposta.parametros()));
        assertEquals(0L, Admin.numero("SELECT count(*) FROM catalogo.modelo WHERE descricao = 'Vários erros juntos'"));
    }

    @Test
    @DisplayName("POST /campos sem chave, com propriedade desconhecida e tipo fora do domínio: todos juntos")
    void criarCampo() {
        var resposta = api.post("/campos", "{\"nomeCampo\":\"x\",\"tipoDado\":\"MOEDA\",\"tamanho\":10}", Map.of())
                .status(400);
        assertEquals(Set.of("Idempotency-Key", "tipoDado", "tamanho"), conjunto(resposta.parametros()));
    }

    @Test
    @DisplayName("Tipo errado num campo e valor inválido noutro: os dois erros, sem repetir o parâmetro do tipo errado")
    void tipoErradoEValorInvalido() {
        var resposta = api.post("/modelos", "{\"idModelo\":\"comp pix\",\"versao\":\"1\",\"descricao\":\"x\"}",
                comChave()).status(400);
        assertEquals(Set.of("idModelo", "versao"), conjunto(resposta.parametros()));
    }

    @Test
    @DisplayName("PATCH de template com situacao e nome em branco: os dois erros juntos")
    void alterarTemplate() {
        String id = criarEstrutural("Estrutura erros juntos");
        var resposta = api.patch("/templates-estruturais/" + id, "{\"nome\":\"  \",\"situacao\":\"PUBLICADO\"}",
                ifMatch(etagEstrutural(id))).status(400);
        assertEquals(Set.of("nome", "situacao"), conjunto(resposta.parametros()));
    }

    @Test
    @DisplayName("PATCH de modelo com situacao e descrição nula: os dois erros juntos")
    void alterarModelo() {
        String etag = api.post("/modelos", "{\"idModelo\":\"MODJUNTO\",\"versao\":1,\"descricao\":\"x\"}",
                comChave()).status(201).etag();
        var resposta = api.patch("/modelos/MODJUNTO/versoes/1", "{\"descricao\":null,\"situacao\":\"ATIVO\"}",
                ifMatch(etag)).status(400);
        assertEquals(Set.of("descricao", "situacao"), conjunto(resposta.parametros()));
    }

    @Test
    @DisplayName("PUT de campos com propriedade desconhecida num item e ordem repetida: todos juntos")
    void substituirCampos() {
        String id = criarEstrutural("Estrutura lista erros juntos");
        var resposta = api.put("/templates-estruturais/" + id + "/campos", "{\"campos\":["
                + "{\"idCampo\":" + idCampo("valor") + ",\"ordem\":1,\"aceitaNuloVazio\":false,\"cor\":\"azul\"},"
                + "{\"idCampo\":" + idCampo("id_transacao") + ",\"ordem\":1,\"aceitaNuloVazio\":false}]}",
                ifMatch(etagEstrutural(id))).status(400);
        assertEquals(Set.of("campos[0].cor", "campos[0].ordem", "campos[1].ordem"), conjunto(resposta.parametros()));
    }
}
