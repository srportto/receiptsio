package br.com.srportto.gestaocomprovantescommand.domain.model.valor;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ValorInvalidoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import java.util.regex.Pattern;

/** Identificador do modelo: maiúsculas, dígitos e sublinhado, de 1 a 10 caracteres (ex.: COMPPIX). */
public record IdModelo(String valor) {

    private static final Pattern FORMATO = Pattern.compile("[A-Z0-9_]{1,10}");

    public IdModelo {
        if (!FORMATO.matcher(Validacao.obrigatorio(valor)).matches()) {
            throw new ValorInvalidoException("deve casar com ^[A-Z0-9_]{1,10}$");
        }
    }

    @Override
    public String toString() {
        return valor;
    }
}
