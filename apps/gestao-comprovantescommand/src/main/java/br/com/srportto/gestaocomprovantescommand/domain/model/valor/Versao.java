package br.com.srportto.gestaocomprovantescommand.domain.model.valor;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ValorInvalidoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;

/** Versão do modelo, de 1 a 999 (não confundir com a versão de controle {@code data_version}). */
public record Versao(int valor) {

    public static final int MINIMA = 1;
    public static final int MAXIMA = 999;

    public Versao {
        if (valor < MINIMA || valor > MAXIMA) {
            throw new ValorInvalidoException("deve estar entre " + MINIMA + " e " + MAXIMA);
        }
    }

    public static Versao de(Integer valor) {
        return new Versao(Validacao.obrigatorio(valor));
    }
}
