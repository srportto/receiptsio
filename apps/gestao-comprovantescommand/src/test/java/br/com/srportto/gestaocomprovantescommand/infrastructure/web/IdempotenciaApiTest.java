package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.ClienteApi;
import br.com.srportto.gestaocomprovantescommand.infrastructure.persistence.Admin;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Requirement "Idempotência na criação", ponta a ponta. */
class IdempotenciaApiTest extends ApiTest {

    private static long templatesComNome(String nome) {
        return Admin.numero("SELECT count(*) FROM catalogo.template_estrutural WHERE nome_template = ?", nome);
    }

    @Test
    @DisplayName("Retry com a mesma chave e o mesmo corpo: mesmo 201, mesmo idTemplate, Location e ETag; um template")
    void retry() {
        String nome = "Estrutura retry " + UUID.randomUUID();
        var chave = comChave();
        var primeira = api.post("/templates-estruturais", "{\"nome\":\"" + nome + "\"}", chave).status(201);
        var repetida = api.post("/templates-estruturais", "{ \"nome\" : \"" + nome + "\" }", chave).status(201)
                .cumpreContrato("TemplateEstrutural");
        assertEquals(primeira.corpo(), repetida.corpo());
        assertEquals(primeira.cabecalho("Location"), repetida.cabecalho("Location"));
        assertEquals(primeira.etag(), repetida.etag());
        assertEquals(1L, templatesComNome(nome));
    }

    @Test
    @DisplayName("Chave reutilizada com outro nome: 422 e nada é criado")
    void outroCorpo() {
        var chave = comChave();
        api.post("/templates-estruturais", "{\"nome\":\"Estrutura A " + chave.values() + "\"}", chave).status(201);
        String outro = "Estrutura B " + UUID.randomUUID();
        api.post("/templates-estruturais", "{\"nome\":\"" + outro + "\"}", chave).status(422)
                .cumpreContrato("ProblemDetails");
        assertEquals(0L, templatesComNome(outro));
    }

    @Test
    @DisplayName("POST /campos sem Idempotency-Key: 400 apontando o header")
    void semChave() {
        assertEquals(List.of("Idempotency-Key"), api.post("/campos", "{\"nomeCampo\":\"x\",\"tipoDado\":\"TEXTO\"}",
                Map.of()).status(400).cumpreContrato("ProblemDetails").parametros());
    }

    @Test
    @Timeout(60)
    @DisplayName("Requisições simultâneas com a mesma chave: um só recurso; a outra recebe a mesma resposta ou 409")
    void simultaneas() throws Exception {
        String nome = "Estrutura simultânea " + UUID.randomUUID();
        var chave = comChave();
        var largada = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            List<CompletableFuture<ClienteApi.Resposta>> respostas = List.of(1, 2).stream()
                    .map(i -> CompletableFuture.supplyAsync(() -> {
                        aguardar(largada);
                        return api.post("/templates-estruturais", "{\"nome\":\"" + nome + "\"}", chave);
                    }, threads)).toList();
            largada.countDown();
            var a = respostas.get(0).get(30, TimeUnit.SECONDS);
            var b = respostas.get(1).get(30, TimeUnit.SECONDS);
            assertTrue(a.status() == 201 || b.status() == 201, a.corpo() + " / " + b.corpo());
            for (var r : List.of(a, b)) {
                assertTrue(r.status() == 201 || r.status() == 409, r.status() + " " + r.corpo());
            }
            if (a.status() == 201 && b.status() == 201) {
                assertEquals(a.corpo(), b.corpo());
            }
            assertEquals(1L, templatesComNome(nome));
        } finally {
            threads.shutdownNow();
        }
    }

    private static void aguardar(CountDownLatch trava) {
        try {
            trava.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
