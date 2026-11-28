package br.com.srportto.gestaocomprovantescommand.domain.exception;

/** Já existe campo com o mesmo nome (sem distinguir maiúsculas) e o mesmo tipo (409). */
public final class CampoJaExisteException extends ConflitoException {

    public CampoJaExisteException(String nomeCampo, String tipoDado) {
        super("Já existe campo " + nomeCampo + " do tipo " + tipoDado);
    }
}
