package br.com.srportto.gestaocomprovantescommand.domain.exception;

/** Modelo ATIVO ou INATIVO é imutável (409). */
public final class ModeloPublicadoException extends ConflitoException {

    public ModeloPublicadoException(String chaveModelo, String situacao) {
        super("Modelo " + chaveModelo + " está " + situacao + ": modelo publicado é imutável");
    }
}
