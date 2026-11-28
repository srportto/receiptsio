package br.com.srportto.gestaocomprovantescommand.domain.model.valor;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ValorInvalidoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;

/** Nome de campo ou de template: não vazio, não só de espaços, até 100 caracteres. */
public record Nome(String valor) {

    public static final int MAXIMO_CARACTERES = 100;

    public Nome {
        Validacao.obrigatorio(valor);
        if (valor.isBlank()) {
            throw new ValorInvalidoException("não pode ser vazio nem só espaços");
        }
        // caracteres contados como code points, como o VARCHAR(n) do PostgreSQL
        if (valor.codePointCount(0, valor.length()) > MAXIMO_CARACTERES) {
            throw new ValorInvalidoException("deve ter até " + MAXIMO_CARACTERES + " caracteres");
        }
    }

    @Override
    public String toString() {
        return valor;
    }
}
