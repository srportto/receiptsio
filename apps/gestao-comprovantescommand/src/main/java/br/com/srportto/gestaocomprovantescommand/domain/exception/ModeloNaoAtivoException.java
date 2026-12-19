package br.com.srportto.gestaocomprovantescommand.domain.exception;

/** O modelo não está ATIVO: não pode emitir comprovante (409). */
public final class ModeloNaoAtivoException extends ConflitoException {

    public ModeloNaoAtivoException(String mensagem) {
        super(mensagem);
    }
}