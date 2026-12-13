package br.com.srportto.gestaocomprovantesquery.domain.model;

import br.com.srportto.gestaocomprovantesquery.domain.exception.ParametrosInvalidosException;
import java.util.UUID;

/** Identificador de template vindo do path: só UUID canônico; o resto é 400 antes de qualquer consulta. */
public record IdTemplate(UUID valor) {

    public static IdTemplate de(String valor) {
        var validacao = new Validacao();
        var uuid = validacao.idTemplate(valor);
        if (!validacao.erros().isEmpty()) {
            throw new ParametrosInvalidosException(validacao.erros());
        }
        return new IdTemplate(uuid);
    }
}
