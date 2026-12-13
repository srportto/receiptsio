package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.ClienteApi;
import br.com.srportto.gestaocomprovantescommand.infrastructure.persistence.Admin;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Publicação × edição do mesmo rascunho, pela API com servidor real (design D3 e requisito "Publicação e edição
 * concorrentes"). Cada repetição clona COMPPIX v2 (rascunho novo, o seed não muda), larga duas threads juntas: uma
 * substitui os campos do template estrutural com o ETag lido antes; a outra publica com o ETag do modelo lido antes.
 *
 * <p>Invariante: se o modelo terminou ATIVO, o template estrutural está PUBLICADO com indexador 1 e a publicação viu o
 * estado final que ela própria publicou. Se a edição venceu com indexador removido, a publicação responde 422 e o
 * modelo fica RASCUNHO. Se a publicação venceu, a edição responde 409 ou 412 e as associações ficam as de antes.
 */
class PublicacaoEdicaoConcorrenteApiTest extends ApiTest {

    private static final int REPETICOES = 20;

    /** Desfechos possíveis: status do PUT, status da publicação e situação final do modelo (ver {@link #uma}). */
    private static final Pattern DESFECHO_PERMITIDO =
            Pattern.compile("PUT=(200|409|412|422) PUB=(200|422) modelo=(ATIVO|RASCUNHO)");

    /** Campos da edição: com indexador 1 (mantém) ou sem nenhum indexador (remove o indexador 1). */
    private static String edicaoMantemIndexador() {
        return lista(item("id_transacao", 1, false, 1), item("valor", 2, false, null));
    }

    private static String edicaoRemoveIndexador() {
        return lista(item("valor", 1, false, null), item("data_hora_transacao", 2, false, null));
    }

    @Test
    @Timeout(600)
    @DisplayName("PUT de campos e publicação simultâneos do mesmo rascunho, 20 vezes: o modelo ATIVO nunca tem template sem a edição validada")
    void edicaoEPublicacaoSimultaneas() throws Exception {
        var desfechos = new TreeMap<String, Integer>();
        for (int i = 0; i < REPETICOES; i++) {
            String desfecho = uma(i % 2 == 0);
            desfechos.merge(desfecho, 1, Integer::sum);
        }
        System.out.println("PublicacaoEdicaoConcorrenteApiTest desfechos (" + REPETICOES + " repetições): " + desfechos);
        // cada repetição já foi conferida por inteiro em uma(); aqui, só a forma do agregado: nenhum desfecho fora do
        // conjunto permitido e o total bate com o número de repetições. Não se exige que cada ordem apareça (ficaria
        // instável: a corrida depende do escalonamento).
        assertEquals(REPETICOES, desfechos.values().stream().mapToInt(Integer::intValue).sum(), desfechos.toString());
        assertTrue(desfechos.keySet().stream().allMatch(d -> DESFECHO_PERMITIDO.matcher(d).matches()),
                "desfecho fora do permitido: " + desfechos);
    }

    /**
     * Uma repetição: clone, corrida, invariantes e limpeza. Devolve o desfecho observado (status do PUT e da
     * publicação, e a situação final do modelo).
     */
    private String uma(boolean mantemIndexador) throws Exception {
        var clone = api.post("/modelos/COMPPIX/versoes/2/clones", null, comChave()).status(201);
        int versao = clone.json().get("versao").asInt();
        String te = clone.json().get("idTemplateEstrutural").asString();
        String etagModelo = clone.etag();
        String etagTe = etagEstrutural(te);
        String associacoesAntes = associacoesEstruturais(te).toString();
        String corpoEdicao = mantemIndexador ? edicaoMantemIndexador() : edicaoRemoveIndexador();
        String caminhoPublicacao = "/modelos/COMPPIX/versoes/" + versao + "/publicacao";
        String caminhoPut = "/templates-estruturais/" + te + "/campos";
        var largada = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            // o atraso aleatório (0 a 15 ms) depois da largada varia a ordem em que as duas chegam ao banco; sem ele
            // a publicação costuma vencer e a outra ordem (edição primeiro) não seria exercitada
            CompletableFuture<ClienteApi.Resposta> edicao = CompletableFuture.supplyAsync(() -> {
                aguardar(largada);
                atrasoAleatorio();
                return api.put(caminhoPut, corpoEdicao, ifMatch(etagTe));
            }, threads);
            CompletableFuture<ClienteApi.Resposta> publicacao = CompletableFuture.supplyAsync(() -> {
                aguardar(largada);
                atrasoAleatorio();
                return api.post(caminhoPublicacao, null, Map.of("Idempotency-Key", UUID.randomUUID().toString(),
                        "If-Match", etagModelo));
            }, threads);
            largada.countDown();
            int statusEdicao = edicao.get(60, TimeUnit.SECONDS).status();
            int statusPublicacao = publicacao.get(60, TimeUnit.SECONDS).status();

            String situacaoModelo = Admin.valor("SELECT situacao FROM catalogo.modelo WHERE id_modelo = 'COMPPIX' "
                    + "AND versao = ?", versao).toString();
            boolean temIndexador = Admin.numero("SELECT count(*) FROM catalogo.template_estrutural_campo "
                    + "WHERE id_template_estrutural = CAST(? AS uuid) AND posicao_indexador = 1", te) > 0;
            String associacoesDepois = associacoesEstruturais(te).toString();
            String situacaoTe = situacaoEstrutural(te);
            String desfecho = "PUT=" + statusEdicao + " PUB=" + statusPublicacao + " modelo=" + situacaoModelo;

            // o PUT só é 200 se veio antes da publicação; então a publicação viu a edição e a respeitou
            assertTrue(List.of(200, 409, 412, 422).contains(statusEdicao), desfecho);
            assertTrue(List.of(200, 422).contains(statusPublicacao), desfecho);
            if ("ATIVO".equals(situacaoModelo)) {
                assertEquals(200, statusPublicacao, desfecho);
                assertEquals("PUBLICADO", situacaoTe, desfecho);
                assertTrue(temIndexador, "modelo ATIVO sem indexador 1: " + desfecho);
                if (statusEdicao == 200) {
                    assertEquals(mantemIndexador, temIndexador, desfecho);
                    assertTrue(mantemIndexador, "publicou o estado editado sem indexador: " + desfecho);
                } else {
                    assertEquals(associacoesAntes, associacoesDepois, desfecho);
                }
            } else {
                assertEquals("RASCUNHO", situacaoModelo, desfecho);
                assertEquals(422, statusPublicacao, desfecho);
                assertEquals(200, statusEdicao, desfecho);
                assertFalse(mantemIndexador, "publicação recusou mas a edição tinha indexador: " + desfecho);
                assertFalse(temIndexador, desfecho);
            }
            return desfecho;
        } finally {
            threads.shutdownNow();
            // modelo pode ter ficado ATIVO: a limpeza desliga os triggers só na conexão de limpeza
            PublicacaoModeloApiTest.apagarModeloPublicado("COMPPIX", versao, true);
        }
    }

    private String situacaoEstrutural(String id) {
        return Admin.valor("SELECT situacao FROM catalogo.template_estrutural WHERE id_template_estrutural = "
                + "CAST(? AS uuid)", id).toString();
    }

    private static List<Object> associacoesEstruturais(String id) {
        return ClonagemModeloApiTest.associacoesEstruturais(id);
    }

    private static void atrasoAleatorio() {
        try {
            Thread.sleep(java.util.concurrent.ThreadLocalRandom.current().nextLong(0, 16));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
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
