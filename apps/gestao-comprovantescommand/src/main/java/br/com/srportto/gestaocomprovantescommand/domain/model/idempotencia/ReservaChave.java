package br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia;

/**
 * Resultado de reservar uma chave de idempotência: {@link Nova} quando esta transação inseriu a linha;
 * {@link Existente} quando ela já existia (hash gravado e, se a criação original terminou, a resposta).
 */
public sealed interface ReservaChave {

    record Nova() implements ReservaChave {
    }

    /** {@code respostaGravada} nula: a linha existe sem resposta (criação original ainda não confirmada). */
    record Existente(String hashCorpo, RespostaCriacao respostaGravada) implements ReservaChave {
    }
}
