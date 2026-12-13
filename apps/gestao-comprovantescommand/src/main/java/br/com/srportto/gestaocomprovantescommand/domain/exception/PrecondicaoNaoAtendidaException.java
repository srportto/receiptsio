package br.com.srportto.gestaocomprovantescommand.domain.exception;

import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.ErroValidacao;
import java.util.List;

/**
 * Pré-condição de uma operação não atendida (422), com todas as violações juntas em {@code errors[]}: publicação
 * sem templates ou sem indexador 1, e versão que passaria de 999.
 */
public final class PrecondicaoNaoAtendidaException extends ExcecaoDeDominio {

    private final transient List<ErroValidacao> erros;

    public PrecondicaoNaoAtendidaException(List<ErroValidacao> erros) {
        super("Pré-condição não atendida: " + erros.size() + " violação(ões)");
        this.erros = List.copyOf(erros);
    }

    public List<ErroValidacao> erros() {
        return erros;
    }
}
