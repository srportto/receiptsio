package br.com.srportto.gestaocomprovantescommand.domain.exception;

import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.ErroValidacao;
import java.util.List;

/** Entrada fora do formato ou dos limites (400), com todos os erros da requisição juntos. */
public final class EntradaInvalidaException extends ExcecaoDeDominio {

    private final transient List<ErroValidacao> erros;

    public EntradaInvalidaException(List<ErroValidacao> erros) {
        super("Requisição inválida: " + erros.size() + " erro(s)");
        this.erros = List.copyOf(erros);
    }

    public List<ErroValidacao> erros() {
        return erros;
    }
}
