package br.com.srportto.gestaocomprovantescommand.domain.model.template;

import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Ordem;
import java.util.Objects;

/** Campo no template variável (sem indexador). */
public record AssociacaoVariavel(IdCampo idCampo, Ordem ordem, boolean aceitaNuloVazio,
        Descricao descricaoCampoTemplate) implements Associacao {

    public AssociacaoVariavel {
        Objects.requireNonNull(idCampo, "idCampo");
        Objects.requireNonNull(ordem, "ordem");
    }
}
