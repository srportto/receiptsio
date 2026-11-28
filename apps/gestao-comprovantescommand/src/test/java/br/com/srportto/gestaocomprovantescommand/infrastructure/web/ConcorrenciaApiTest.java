package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.com.srportto.gestaocomprovantescommand.ClienteApi;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Timeout;

/** D11: dois PATCH com o mesmo ETag em paralelo → exatamente um 200 e um 412; vale a alteração do vencedor. */
class ConcorrenciaApiTest extends ApiTest {

    @RepeatedTest(3)
    @Timeout(60)
    @DisplayName("Dois PATCH simultâneos com o mesmo ETag: um 200 e um 412")
    void doisPatchMesmoEtag() throws Exception {
        String id = criarEstrutural("Estrutura corrida");
        String etag = etagEstrutural(id);
        var largada = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            List<CompletableFuture<ClienteApi.Resposta>> envios = List.of("A", "B").stream()
                    .map(nome -> CompletableFuture.supplyAsync(() -> {
                        aguardar(largada);
                        return api.patch("/templates-estruturais/" + id, "{\"nome\":\"" + nome + "\"}",
                                ifMatch(etag));
                    }, threads)).toList();
            long inicio = System.nanoTime();
            largada.countDown();
            var a = envios.get(0).get(30, TimeUnit.SECONDS);
            var b = envios.get(1).get(30, TimeUnit.SECONDS);
            long ms = (System.nanoTime() - inicio) / 1_000_000;
            System.out.println("ConcorrenciaApiTest: " + a.status() + " e " + b.status() + " em " + ms + " ms");

            assertEquals(List.of(200, 412), java.util.stream.Stream.of(a.status(), b.status()).sorted().toList());
            var vencedor = a.status() == 200 ? a : b;
            assertEquals(vencedor.json().get("nome").asString(),
                    api.get("/templates-estruturais/" + id).json().get("nome").asString());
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
