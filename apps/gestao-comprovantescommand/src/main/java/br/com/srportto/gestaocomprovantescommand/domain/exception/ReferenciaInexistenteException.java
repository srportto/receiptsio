package br.com.srportto.gestaocomprovantescommand.domain.exception;

import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.ErroValidacao;
import java.util.List;

/** A requisição é válida, mas referencia template ou campo que não existe (422), apontando cada referência. */
public final class ReferenciaInexistenteException extends ExcecaoDeDominio {

    private final transient List<ErroValidacao> erros;

    public ReferenciaInexistenteException(List<ErroValidacao> erros) {
        super("Referência inexistente: " + erros.size() + " item(ns)");
        this.erros = List.copyOf(erros);
    }

    public List<ErroValidacao> erros() {
        return erros;
    }
}
