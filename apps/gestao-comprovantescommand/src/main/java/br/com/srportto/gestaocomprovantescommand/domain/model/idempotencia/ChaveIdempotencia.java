package br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ValorInvalidoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Chave de idempotência no escopo da rota (PK {@code (rota, chave)} de {@code catalogo.chave_idempotencia}): a mesma
 * chave em rotas diferentes são chaves diferentes.
 */
public record ChaveIdempotencia(String rota, String valor) {

    private static final Pattern FORMATO = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    public ChaveIdempotencia {
        Objects.requireNonNull(rota, "rota");
        if (!FORMATO.matcher(Validacao.obrigatorio(valor)).matches()) {
            throw new ValorInvalidoException("deve ter de 1 a 64 caracteres em [A-Za-z0-9_-]");
        }
    }
}
