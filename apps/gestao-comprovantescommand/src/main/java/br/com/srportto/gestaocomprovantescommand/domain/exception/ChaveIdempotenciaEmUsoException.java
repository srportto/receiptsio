package br.com.srportto.gestaocomprovantescommand.domain.exception;

/** A chave existe, mas ainda sem resposta gravada (outra requisição em andamento): 409, o cliente repete depois. */
public final class ChaveIdempotenciaEmUsoException extends ConflitoException {

    public ChaveIdempotenciaEmUsoException() {
        super("Requisição com esta Idempotency-Key ainda em processamento");
    }
}
