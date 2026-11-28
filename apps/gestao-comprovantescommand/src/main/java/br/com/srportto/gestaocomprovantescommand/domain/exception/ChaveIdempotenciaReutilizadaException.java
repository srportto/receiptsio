package br.com.srportto.gestaocomprovantescommand.domain.exception;

/** A mesma Idempotency-Key chegou com outro corpo na mesma rota (422); nada é criado. */
public final class ChaveIdempotenciaReutilizadaException extends ExcecaoDeDominio {

    public ChaveIdempotenciaReutilizadaException() {
        super("Idempotency-Key já usada com outro corpo nesta rota");
    }
}
