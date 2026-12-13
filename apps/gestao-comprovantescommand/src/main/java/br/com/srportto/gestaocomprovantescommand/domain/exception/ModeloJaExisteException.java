package br.com.srportto.gestaocomprovantescommand.domain.exception;

/**
 * Criação de modelo para um idModelo que já tem versões (409); nada muda. O detalhe aponta o caminho certo para outra
 * versão: clonar uma versão existente.
 */
public final class ModeloJaExisteException extends ConflitoException {

    public ModeloJaExisteException(String idModelo) {
        super("Modelo " + idModelo + " já existe. Para criar outra versão, clone uma existente com "
                + "POST /modelos/" + idModelo + "/versoes/{versao}/clones");
    }
}
