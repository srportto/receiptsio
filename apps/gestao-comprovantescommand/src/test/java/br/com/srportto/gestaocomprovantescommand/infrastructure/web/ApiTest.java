package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import br.com.srportto.gestaocomprovantescommand.BancoDeTeste;
import br.com.srportto.gestaocomprovantescommand.ClienteApi;
import br.com.srportto.gestaocomprovantescommand.infrastructure.persistence.Admin;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Base dos testes de API: servidor real em porta aleatória, PostgreSQL real com o seed e a role
 * {@code catalogo_escrita}. Mesmo contexto dos demais testes de integração (cache do Spring).
 *
 * <p>Seed: COMPPIX v1 INATIVO / v2 ATIVO / v3 RASCUNHO; COMPTED v1 ATIVO; COMPBOL v1 ATIVO / v2 RASCUNHO. Os
 * testes só alteram recursos que eles mesmos criam; o seed é lido ou recebe tentativas recusadas.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
abstract class ApiTest {

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registro) {
        BancoDeTeste.registrar(registro);
    }

    @LocalServerPort
    int porta;

    ClienteApi api;

    @BeforeEach
    void iniciarCliente() {
        api = new ClienteApi(porta);
    }

    static Map<String, String> comChave() {
        return Map.of("Idempotency-Key", UUID.randomUUID().toString());
    }

    static Map<String, String> ifMatch(String etag) {
        return Map.of("If-Match", etag);
    }

    /** Cria template estrutural em RASCUNHO pela API e devolve o id. */
    String criarEstrutural(String nome) {
        return api.post("/templates-estruturais", "{\"nome\":\"" + nome + "\"}", comChave()).status(201)
                .json().get("idTemplate").asString();
    }

    String criarVariavel(String nome) {
        return api.post("/templates-variaveis", "{\"nome\":\"" + nome + "\"}", comChave()).status(201)
                .json().get("idTemplate").asString();
    }

    String etagEstrutural(String id) {
        return api.get("/templates-estruturais/" + id).status(200).etag();
    }

    static String templateEstruturalDe(String idModelo, int versao) {
        return Admin.valor("SELECT id_template_estrutural::text FROM catalogo.modelo WHERE id_modelo = ? "
                + "AND versao = ?", idModelo, versao).toString();
    }

    static String templateVariavelDe(String idModelo, int versao) {
        return Admin.valor("SELECT id_template_variavel::text FROM catalogo.modelo WHERE id_modelo = ? "
                + "AND versao = ?", idModelo, versao).toString();
    }

    static long idCampo(String nome) {
        return Admin.numero("SELECT min(id_campo) FROM catalogo.campo WHERE nome_campo = ?", nome);
    }

    /** Item da lista do PUT …/campos. */
    static String item(String campo, int ordem, boolean aceitaNulo, Integer indexador) {
        return "{\"idCampo\":" + idCampo(campo) + ",\"ordem\":" + ordem + ",\"aceitaNuloVazio\":" + aceitaNulo
                + (indexador == null ? "" : ",\"posicaoIndexador\":" + indexador) + "}";
    }

    static String lista(String... itens) {
        return "{\"campos\":[" + String.join(",", itens) + "]}";
    }
}
