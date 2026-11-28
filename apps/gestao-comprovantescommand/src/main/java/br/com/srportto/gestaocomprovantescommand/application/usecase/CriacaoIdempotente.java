package br.com.srportto.gestaocomprovantescommand.application.usecase;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ChaveIdempotenciaEmUsoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ChaveIdempotenciaReutilizadaException;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ChaveIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.CorpoCanonico;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.HashCorpo;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ReservaChave;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.ChavesIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;
import java.util.function.Supplier;

/**
 * Fluxo de idempotência das criações (design D6), numa transação só: reserva a chave com o hash do corpo canônico;
 * chave nova cria o recurso e grava a resposta; chave existente com o mesmo hash devolve a resposta gravada (replay);
 * com outro hash, 422. Erro de negócio na criação desfaz a transação inteira, reserva incluída.
 */
final class CriacaoIdempotente {

    private final Transacao transacao;
    private final ChavesIdempotencia chaves;

    CriacaoIdempotente(Transacao transacao, ChavesIdempotencia chaves) {
        this.transacao = transacao;
        this.chaves = chaves;
    }

    RespostaCriacao executar(ChaveIdempotencia chave, CorpoCanonico corpo, Supplier<RespostaCriacao> criacao) {
        String hash = HashCorpo.de(corpo);
        return transacao.executar(() -> switch (chaves.reservar(chave, hash)) {
            case ReservaChave.Nova _ -> criarEGravar(chave, criacao);
            case ReservaChave.Existente(var hashGravado, _) when !hashGravado.equals(hash) ->
                    throw new ChaveIdempotenciaReutilizadaException();
            case ReservaChave.Existente(_, var resposta) when resposta == null ->
                    throw new ChaveIdempotenciaEmUsoException();
            case ReservaChave.Existente(_, var resposta) -> resposta;
        });
    }

    private RespostaCriacao criarEGravar(ChaveIdempotencia chave, Supplier<RespostaCriacao> criacao) {
        RespostaCriacao resposta = criacao.get();
        chaves.gravarResposta(chave, resposta);
        return resposta;
    }
}
