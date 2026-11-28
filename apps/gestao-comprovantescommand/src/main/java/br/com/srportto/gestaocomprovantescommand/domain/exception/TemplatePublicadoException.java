package br.com.srportto.gestaocomprovantescommand.domain.exception;

/** Template PUBLICADO não muda mais (409): a saída é criar outro template. */
public final class TemplatePublicadoException extends ConflitoException {

    public TemplatePublicadoException(String idTemplate) {
        super("Template " + idTemplate + " está PUBLICADO e é imutável; crie outro template");
    }
}
