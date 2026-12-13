package br.com.srportto.gestaocomprovantescommand.domain.model.valor;

import br.com.srportto.gestaocomprovantescommand.domain.exception.PrecondicaoNaoAtendidaException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ValorInvalidoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.ErroValidacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import java.util.List;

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

    /**
     * Próxima versão de um modelo: 1 sem versões, senão a maior mais 1. Com {@link #MAXIMA} versões o teto foi
     * atingido e a operação é recusada (422, em {@code versao}).
     */
    public static Versao proxima(Integer maxAtual) {
        if (maxAtual == null) {
            return new Versao(MINIMA);
        }
        if (maxAtual >= MAXIMA) {
            throw new PrecondicaoNaoAtendidaException(List.of(
                    new ErroValidacao("versao", "o modelo já tem " + maxAtual + " versões")));
        }
        return new Versao(maxAtual + 1);
    }
}
