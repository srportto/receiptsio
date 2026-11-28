package br.com.srportto.gestaocomprovantescommand.domain.model.valor;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ValorInvalidoException;

/** Posição do campo entre os indexadores do comprovante, de 1 a 5 (única por template estrutural). */
public record PosicaoIndexador(int valor) {

    public static final int MINIMA = 1;
    public static final int MAXIMA = 5;

    public PosicaoIndexador {
        if (valor < MINIMA || valor > MAXIMA) {
            throw new ValorInvalidoException("deve estar entre " + MINIMA + " e " + MAXIMA);
        }
    }
}
