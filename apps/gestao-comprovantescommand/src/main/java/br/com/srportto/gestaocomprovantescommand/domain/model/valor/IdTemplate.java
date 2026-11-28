package br.com.srportto.gestaocomprovantescommand.domain.model.valor;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ValorInvalidoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/** Identificador do template (UUIDv7 gerado na criação). */
public record IdTemplate(UUID valor) {

    // UUID.fromString aceita formas abreviadas como "1-1-1-1-1"; aqui só a forma canônica de 36 caracteres
    private static final Pattern FORMATO =
            Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    public IdTemplate {
        Objects.requireNonNull(valor, "valor");
    }

    public static IdTemplate de(String texto) {
        if (!FORMATO.matcher(Validacao.obrigatorio(texto)).matches()) {
            throw new ValorInvalidoException("deve ser um UUID");
        }
        return new IdTemplate(UUID.fromString(texto));
    }

    @Override
    public String toString() {
        return valor.toString();
    }
}
