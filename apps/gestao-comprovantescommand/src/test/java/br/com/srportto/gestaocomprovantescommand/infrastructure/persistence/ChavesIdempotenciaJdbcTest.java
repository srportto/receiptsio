package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.application.usecase.CriarTemplateService;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ChaveIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ReservaChave;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.CriarTemplateUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Campos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesEstruturais;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;

/** Chave de idempotência no banco real: reserva, replay exato, duas threads com a mesma chave e expurgo. */
class ChavesIdempotenciaJdbcTest extends IntegracaoPersistencia {

    @Autowired
    ChavesIdempotenciaJdbc chaves;
    @Autowired
    ExpurgoChavesIdempotencia expurgo;
    @Autowired
    TemplatesEstruturais estruturais;
    @Autowired
    Campos campos;
    @Autowired
    Transacao transacao;

    @Test
    @DisplayName("Reserva nova, depois existente sem resposta, depois com a resposta gravada (ETag e corpo exatos)")
    void reservaEReplay() {
        var chave = new ChaveIdempotencia("TESTE /reserva", "k-" + UUID.randomUUID());
        assertInstanceOf(ReservaChave.Nova.class, transacao.executar(() -> chaves.reservar(chave, "h1")));
        assertEquals(new ReservaChave.Existente("h1", null), transacao.executar(() -> chaves.reservar(chave, "h2")));

        var resposta = new RespostaCriacao(201, "/templates-estruturais/x", "\"0\"", "{\"b\": 1,  \"a\":[2]}");
        transacao.executar(() -> {
            chaves.gravarResposta(chave, resposta);
            return null;
        });
        assertEquals(new ReservaChave.Existente("h1", resposta), transacao.executar(() -> chaves.reservar(chave, "h1")));
    }

    @Test
    @DisplayName("Resposta sem ETag (campo) volta com ETag nulo")
    void semEtag() {
        var chave = new ChaveIdempotencia("TESTE /sem-etag", "k-" + UUID.randomUUID());
        var resposta = new RespostaCriacao(201, "/campos/1", null, "{\"idCampo\":1}");
        transacao.executar(() -> {
            chaves.reservar(chave, "h");
            chaves.gravarResposta(chave, resposta);
            return null;
        });
        var existente = (ReservaChave.Existente) transacao.executar(() -> chaves.reservar(chave, "h"));
        assertNull(existente.respostaGravada().etag());
        assertEquals(resposta, existente.respostaGravada());
    }

    @Test
    @Timeout(30)
    @DisplayName("Duas threads com a mesma chave: a segunda espera a primeira confirmar e repete a resposta; um só template")
    void duasThreadsMesmaChave() throws Exception {
        String nome = "IT Concorrência " + UUID.randomUUID();
        var dentroDaCriacao = new CountDownLatch(1);
        var liberar = new CountDownLatch(1);
        CriarTemplateUseCase criar = new CriarTemplateService<TemplateEstrutural>(CriarTemplateService.ROTA_ESTRUTURAL,
                transacao, chaves, estruturais, campos, detalhe -> {
                    dentroDaCriacao.countDown();
                    aguardar(liberar);
                    var template = detalhe.template();
                    return new RespostaCriacao(201, "/templates-estruturais/" + template.idTemplate(), "\"0\"",
                            "{\"idTemplate\":\"" + template.idTemplate() + "\"}");
                });
        var comando = new CriarTemplateUseCase.Comando("concorrente-" + UUID.randomUUID(), nome, null);

        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            Future<RespostaCriacao> primeira = threads.submit(() -> criar.criar(comando));
            assertTrue(dentroDaCriacao.await(10, TimeUnit.SECONDS));
            Future<RespostaCriacao> segunda = threads.submit(() -> criar.criar(comando));
            esperarSessaoBloqueadaNaChave();
            liberar.countDown();

            assertEquals(primeira.get(10, TimeUnit.SECONDS), segunda.get(10, TimeUnit.SECONDS));
            assertEquals(1L, Admin.numero(
                    "SELECT count(*) FROM catalogo.template_estrutural WHERE nome_template = ?", nome));
        } finally {
            liberar.countDown();
            threads.shutdownNow();
        }
    }

    @Test
    @DisplayName("Expurgo: apaga chaves com mais de 24 h, em lotes, e mantém as recentes")
    void expurgo() {
        String rota = "TESTE /expurgo-" + UUID.randomUUID();
        for (String valor : List.of("antiga-1", "antiga-2", "antiga-3", "recente")) {
            transacao.executar(() -> chaves.reservar(new ChaveIdempotencia(rota, valor), "h"));
        }
        Admin.executar("UPDATE catalogo.chave_idempotencia SET data_hora_criacao = now() - interval '25 hours' "
                + "WHERE rota = ? AND chave LIKE 'antiga-%'", rota);

        assertEquals(3, chaves.expurgar(Duration.ofHours(24), 2));
        assertEquals(List.of("recente"),
                Admin.coluna("SELECT chave FROM catalogo.chave_idempotencia WHERE rota = ?", rota));

        Admin.executar("UPDATE catalogo.chave_idempotencia SET data_hora_criacao = now() - interval '25 hours' "
                + "WHERE rota = ?", rota);
        assertTrue(expurgo.executar() >= 1);
        assertEquals(0L, Admin.numero("SELECT count(*) FROM catalogo.chave_idempotencia WHERE rota = ?", rota));
    }

    /** Espera até uma sessão da aplicação ficar bloqueada por lock no INSERT da chave (a segunda thread). */
    private static void esperarSessaoBloqueadaNaChave() throws InterruptedException {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < limite) {
            long bloqueadas = Admin.numero("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock' "
                    + "AND query ILIKE '%chave_idempotencia%'");
            if (bloqueadas > 0) {
                return;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("a segunda requisição não chegou a esperar pela chave");
    }

    private static void aguardar(CountDownLatch trava) {
        try {
            if (!trava.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("trava não liberada");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
