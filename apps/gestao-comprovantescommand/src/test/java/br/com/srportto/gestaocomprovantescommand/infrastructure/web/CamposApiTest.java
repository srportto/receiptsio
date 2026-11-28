package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.infrastructure.persistence.Admin;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Requirement "Criar campo" e GET /campos/{idCampo} (sem ETag). */
class CamposApiTest extends ApiTest {

    @Test
    @DisplayName("Campo novo: 201 com idCampo gerado e Location; GET devolve o campo, sem ETag")
    void campoNovo() {
        var criado = api.post("/campos", "{\"nomeCampo\":\"codigo_autenticacao\",\"tipoDado\":\"TEXTO\","
                + "\"descricaoBase\":\"Código de autenticação\"}", comChave()).status(201).cumpreContrato("Campo");
        long id = criado.json().get("idCampo").asLong();
        assertEquals("/campos/" + id, criado.cabecalho("Location"));
        var lido = api.get("/campos/" + id).status(200).cumpreContrato("Campo");
        assertEquals("codigo_autenticacao", lido.json().get("nomeCampo").asString());
        assertEquals("", lido.cabecalho("ETag"));
    }

    @Test
    @DisplayName("Nome (sem distinguir maiúsculas) e tipo repetidos: 409 e nenhum campo criado")
    void nomeETipoRepetidos() {
        api.post("/campos", "{\"nomeCampo\":\"VALOR\",\"tipoDado\":\"DECIMAL\"}", comChave()).status(409)
                .cumpreContrato("ProblemDetails").semDetalhesInternos();
        assertEquals(1L, Admin.numero("SELECT count(*) FROM catalogo.campo WHERE lower(nome_campo) = 'valor' "
                + "AND tipo_dado = 'DECIMAL'"));
    }

    @Test
    @DisplayName("Mesmo nome com outro tipo: 201")
    void mesmoNomeOutroTipo() {
        api.post("/campos", "{\"nomeCampo\":\"valor\",\"tipoDado\":\"TEXTO\"}", comChave()).status(201)
                .cumpreContrato("Campo");
    }

    @Test
    @DisplayName("Tipo fora do domínio: 400 apontando tipoDado")
    void tipoForaDoDominio() {
        var resposta = api.post("/campos", "{\"nomeCampo\":\"x\",\"tipoDado\":\"MOEDA\"}", comChave()).status(400)
                .cumpreContrato("ProblemDetails");
        assertEquals(List.of("tipoDado"), resposta.parametros());
    }

    @Test
    @DisplayName("Propriedades em snake_case: 400 apontando todas as propriedades desconhecidas")
    void snakeCase() {
        var resposta = api.post("/campos", "{\"nome_campo\":\"x\",\"tipo_dado\":\"TEXTO\"}", comChave()).status(400)
                .cumpreContrato("ProblemDetails");
        assertTrue(resposta.parametros().containsAll(List.of("nome_campo", "tipo_dado")), resposta.corpo());
    }

    @Test
    @DisplayName("Campo inexistente: 404; id fora do formato: 400")
    void consultarInexistente() {
        api.get("/campos/9999999").status(404).cumpreContrato("ProblemDetails");
        assertEquals(List.of("idCampo"), api.get("/campos/abc").status(400).cumpreContrato("ProblemDetails")
                .parametros());
    }
}
