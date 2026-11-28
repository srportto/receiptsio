package br.com.srportto.gestaocomprovantescommand.domain.exception;

/** O recurso identificado no path não existe (404). Referência no corpo inexistente é 422, não esta. */
public final class RecursoNaoEncontradoException extends ExcecaoDeDominio {

    public RecursoNaoEncontradoException(String mensagem) {
        super(mensagem);
    }
}
