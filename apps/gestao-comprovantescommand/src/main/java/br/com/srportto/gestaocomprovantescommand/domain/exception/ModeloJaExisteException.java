package br.com.srportto.gestaocomprovantescommand.domain.exception;

/** Já existe modelo com o mesmo idModelo e versão (409); o existente não muda. */
public final class ModeloJaExisteException extends ConflitoException {

    public ModeloJaExisteException(String chaveModelo) {
        super("Modelo " + chaveModelo + " já existe");
    }
}
