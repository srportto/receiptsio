package br.com.srportto.gestaocomprovantescommand.domain.exception;

/** Um tipo de valor recusou o valor bruto; a {@code Validacao} anexa o nome do parâmetro e acumula. */
public final class ValorInvalidoException extends ExcecaoDeDominio {

    public ValorInvalidoException(String mensagem) {
        super(mensagem);
    }
}
