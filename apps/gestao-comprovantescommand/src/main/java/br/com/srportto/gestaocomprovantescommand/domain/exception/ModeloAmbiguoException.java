package br.com.srportto.gestaocomprovantescommand.domain.exception;

/**
 * O modelo ATIVO tem campos diferentes com o mesmo nome na união dos templates: não pode emitir comprovante (409).
 * Só alcança modelos publicados antes da regra de publicação (design D5).
 */
public final class ModeloAmbiguoException extends ConflitoException {

    public ModeloAmbiguoException(String mensagem) {
        super(mensagem);
    }
}
