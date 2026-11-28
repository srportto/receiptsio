package br.com.srportto.gestaocomprovantescommand.domain.model.valor;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ValorInvalidoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import java.util.Arrays;

/** Tipo de dado de um campo; o domínio é fechado (CHECK no banco). */
public enum TipoDado {
    TEXTO, INTEIRO, DECIMAL, DATA, DATA_HORA, BOOLEANO, UUID;

    /** Converte o texto do contrato; fora do domínio vira erro de entrada (400), sem consultar o banco. */
    public static TipoDado de(String texto) {
        Validacao.obrigatorio(texto);
        return Arrays.stream(values())
                .filter(tipo -> tipo.name().equals(texto))
                .findFirst()
                .orElseThrow(() -> new ValorInvalidoException("deve ser um de " + Arrays.toString(values())));
    }
}
