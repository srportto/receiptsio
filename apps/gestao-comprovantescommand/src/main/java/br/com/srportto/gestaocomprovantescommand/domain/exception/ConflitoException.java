package br.com.srportto.gestaocomprovantescommand.domain.exception;

/** Estado atual do recurso impede a operação (409): publicado, já existente ou chave de idempotência em uso. */
public abstract sealed class ConflitoException extends ExcecaoDeDominio
        permits ModeloPublicadoException, TemplatePublicadoException, ModeloJaExisteException,
        CampoJaExisteException, ChaveIdempotenciaEmUsoException, ConflitoNoBancoException {

    protected ConflitoException(String mensagem) {
        super(mensagem);
    }
}
