package br.com.srportto.gestaocomprovantescommand.domain.model.valor;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ValorInvalidoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;

/** Identificador do campo (identity do banco), a partir de 1. */
public record IdCampo(long valor) {

    public IdCampo {
        if (valor < 1) {
            throw new ValorInvalidoException("deve ser maior ou igual a 1");
        }
    }

    public static IdCampo de(Long valor) {
        return new IdCampo(Validacao.obrigatorio(valor));
    }

    @Override
    public String toString() {
        return Long.toString(valor);
    }
}
