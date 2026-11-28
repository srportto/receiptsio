package br.com.srportto.gestaocomprovantescommand.domain.exception;

/** O If-Match não corresponde à versão atual do recurso (412): outro cliente alterou antes. */
public final class VersaoDesatualizadaException extends ExcecaoDeDominio {

    public VersaoDesatualizadaException(long esperada, long atual) {
        super("Versão informada " + esperada + " diferente da atual " + atual);
    }

    /** Outro cliente gravou entre a leitura e a gravação (lock otimista recusado no banco). */
    public VersaoDesatualizadaException() {
        super("O recurso foi alterado por outra requisição; leia de novo e use o ETag atual");
    }
}
