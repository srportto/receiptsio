package br.com.srportto.gestaocomprovantescommand.domain.model.valor;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ValorInvalidoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;

/** Posição do campo no template, a partir de 1 (única por template). */
public record Ordem(int valor) implements Comparable<Ordem> {

    public Ordem {
        if (valor < 1) {
            throw new ValorInvalidoException("deve ser maior ou igual a 1");
        }
    }

    public static Ordem de(Integer valor) {
        return new Ordem(Validacao.obrigatorio(valor));
    }

    @Override
    public int compareTo(Ordem outra) {
        return Integer.compare(valor, outra.valor);
    }
}
