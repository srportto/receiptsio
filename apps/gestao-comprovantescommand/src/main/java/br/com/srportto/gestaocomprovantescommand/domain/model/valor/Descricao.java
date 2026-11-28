package br.com.srportto.gestaocomprovantescommand.domain.model.valor;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ValorInvalidoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;

/** Descrição de até 1000 caracteres. Onde é opcional, a ausência é {@code null}, nunca uma descrição vazia. */
public record Descricao(String valor) {

    public static final int MAXIMO_CARACTERES = 1000;

    public Descricao {
        Validacao.obrigatorio(valor);
        if (valor.codePointCount(0, valor.length()) > MAXIMO_CARACTERES) {
            throw new ValorInvalidoException("deve ter até " + MAXIMO_CARACTERES + " caracteres");
        }
    }

    /** Descrição obrigatória (a do modelo): além do limite, não pode ser vazia nem só espaços. */
    public static Descricao obrigatoria(String valor) {
        var descricao = new Descricao(valor);
        if (valor.isBlank()) {
            throw new ValorInvalidoException("não pode ser vazia nem só espaços");
        }
        return descricao;
    }

    @Override
    public String toString() {
        return valor;
    }
}
