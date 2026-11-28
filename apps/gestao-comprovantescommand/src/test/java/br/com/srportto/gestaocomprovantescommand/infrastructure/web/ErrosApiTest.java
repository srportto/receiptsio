package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.BancoDeTeste;
import br.com.srportto.gestaocomprovantescommand.infrastructure.persistence.Admin;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tratador central (design D9): 400, 413, 415, 409 vindo do banco (23514) e 503 por lock retido. */
class ErrosApiTest extends ApiTest {

    @Test
    @DisplayName("Corpo acima de 64 KB: 413 em Problem Details")
    void corpoGrande() {
        api.post("/campos", "{\"nomeCampo\":\"" + "a".repeat(70_000) + "\",\"tipoDado\":\"TEXTO\"}", comChave())
                .status(413).cumpreContrato("ProblemDetails");
    }

    @Test
    @DisplayName("Content-Type errado: 415 (texto no POST; application/json no PATCH)")
    void tipoDeMidia() {
        var cabecalhos = new java.util.HashMap<>(comChave());
        cabecalhos.put("Content-Type", "text/plain");
        api.enviar("POST", "/campos", "x", cabecalhos).status(415).cumpreContrato("ProblemDetails");
        String id = criarEstrutural("Estrutura 415");
        api.enviar("PATCH", "/templates-estruturais/" + id, "{\"nome\":\"x\"}",
                Map.of("Content-Type", "application/json", "If-Match", etagEstrutural(id))).status(415)
                .cumpreContrato("ProblemDetails");
    }

    @Test
    @DisplayName("JSON malformado, corpo que não é objeto e tipo errado: 400 em Problem Details")
    void corpoInvalido() {
        api.post("/campos", "{\"nomeCampo\":", comChave()).status(400).cumpreContrato("ProblemDetails")
                .semDetalhesInternos();
        api.post("/campos", "[1,2]", comChave()).status(400).cumpreContrato("ProblemDetails");
        assertEquals(java.util.List.of("versao"), api.post("/modelos",
                "{\"idModelo\":\"MODTIPO\",\"versao\":\"1\",\"descricao\":\"x\"}", comChave()).status(400)
                .cumpreContrato("ProblemDetails").parametros());
    }

    @Test
    @DisplayName("Situação divergente pega pelo banco: template RASCUNHO de modelo publicado por SQL → 409, nome igual")
    void situacaoDivergente() {
        String te = criarEstrutural("Estrutura divergente");
        String tv = criarVariavel("Variáveis divergente");
        api.put("/templates-estruturais/" + te + "/campos", lista(item("id_transacao", 1, false, 1)),
                ifMatch(etagEstrutural(te))).status(200);
        // publicação feita fora da aplicação: o template continua RASCUNHO, mas o trigger da v1.0.05 o protege
        Admin.executar("INSERT INTO catalogo.modelo (id_modelo, versao, descricao, situacao, id_template_estrutural, "
                + "id_template_variavel) VALUES ('DIVERG', 1, 'publicado por SQL', 'ATIVO', ?::uuid, ?::uuid)", te, tv);

        api.patch("/templates-estruturais/" + te, "{\"nome\":\"Renomeado\"}", ifMatch(etagEstrutural(te)))
                .status(409).cumpreContrato("ProblemDetails").semDetalhesInternos();
        assertEquals("Estrutura divergente", Admin.valor("SELECT nome_template FROM catalogo.template_estrutural "
                + "WHERE id_template_estrutural = ?::uuid", te));
    }

    @Test
    @DisplayName("Lock retido por outra sessão além do lock_timeout: 503 com Retry-After em poucos segundos")
    void lockRetido() throws Exception {
        String id = criarEstrutural("Estrutura lock");
        String etag = etagEstrutural(id);
        try (var conexao = BancoDeTeste.conexaoAdmin()) {
            conexao.setAutoCommit(false);
            try (var trava = conexao.prepareStatement("SELECT 1 FROM catalogo.template_estrutural "
                    + "WHERE id_template_estrutural = ?::uuid FOR UPDATE")) {
                trava.setString(1, id);
                trava.executeQuery().close();
            }
            long inicio = System.nanoTime();
            var resposta = api.patch("/templates-estruturais/" + id, "{\"nome\":\"x\"}", ifMatch(etag)).status(503)
                    .cumpreContrato("ProblemDetails").semDetalhesInternos();
            long ms = (System.nanoTime() - inicio) / 1_000_000L;
            System.out.println("ErrosApiTest.lockRetido: 503 em " + ms + " ms (lock_timeout = 2000 ms)");
            assertTrue(resposta.cabecalho("Retry-After").matches("[1-9][0-9]*"), resposta.cabecalho("Retry-After"));
            assertTrue(ms >= 1_900, "respondeu antes do lock_timeout: " + ms + " ms");
            assertTrue(ms < 4_000, "deveria responder logo após o lock_timeout: " + ms + " ms");
            conexao.rollback();
        }
        // a conexão voltou ao pool: a mesma alteração passa depois que o lock sai
        api.patch("/templates-estruturais/" + id, "{\"nome\":\"x\"}", ifMatch(etag)).status(200);
    }
}
