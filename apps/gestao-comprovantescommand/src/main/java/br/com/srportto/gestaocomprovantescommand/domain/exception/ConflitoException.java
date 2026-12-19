package br.com.srportto.gestaocomprovantescommand.domain.exception;

/** Estado atual do recurso impede a operação (409): publicado, já existente, não disponível para emissão ou chave em uso. */
public abstract sealed class ConflitoException extends ExcecaoDeDominio
        permits ModeloPublicadoException, TemplatePublicadoException, ModeloJaExisteException,
        CampoJaExisteException, ChaveIdempotenciaEmUsoException, ConflitoNoBancoException,
        ModeloNaoAtivoException, ModeloAmbiguoException {

    protected ConflitoException(String mensagem) {
        super(mensagem);
    }
}
