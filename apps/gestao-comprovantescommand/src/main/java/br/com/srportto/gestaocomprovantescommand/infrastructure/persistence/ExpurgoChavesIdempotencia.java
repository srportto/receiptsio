package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Expurgo das chaves de idempotência (design D6): de hora em hora apaga as que passaram de 24 h, em lotes de 1000.
 * A regra fica na aplicação, não num job do banco.
 */
@Component
public class ExpurgoChavesIdempotencia {

    private static final Logger LOG = LoggerFactory.getLogger(ExpurgoChavesIdempotencia.class);

    /** O contrato garante o replay por pelo menos 24 h. */
    static final Duration RETENCAO = Duration.ofHours(24);
    /** Lote pequeno: DELETE curto, sem segurar locks nem inchar o WAL de uma vez. */
    static final int TAMANHO_LOTE = 1000;

    private final ChavesIdempotenciaJdbc chaves;

    ExpurgoChavesIdempotencia(ChavesIdempotenciaJdbc chaves) {
        this.chaves = chaves;
    }

    @Scheduled(cron = "${app.idempotencia.expurgo.cron:0 0 * * * *}")
    void agendado() {
        executar();
    }

    /** Executa um expurgo completo e devolve quantas chaves apagou. */
    public int executar() {
        int apagadas = chaves.expurgar(RETENCAO, TAMANHO_LOTE);
        if (apagadas > 0) {
            LOG.info("Expurgo de chaves de idempotência: {} apagada(s)", apagadas);
        } else {
            // a cada hora sem nada a apagar: INFO aqui seria ruído no log
            LOG.debug("Expurgo de chaves de idempotência: nada a apagar");
        }
        return apagadas;
    }
}
