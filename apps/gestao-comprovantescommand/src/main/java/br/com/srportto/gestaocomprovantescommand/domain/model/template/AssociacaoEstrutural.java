package br.com.srportto.gestaocomprovantescommand.domain.model.template;

import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Ordem;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.PosicaoIndexador;
import java.util.Objects;

/** Campo no template estrutural. Indexador ({@code posicaoIndexador} não nulo) nunca aceita nulo ou vazio. */
public record AssociacaoEstrutural(IdCampo idCampo, Ordem ordem, boolean aceitaNuloVazio,
        PosicaoIndexador posicaoIndexador, Descricao descricaoCampoTemplate) implements Associacao {

    public AssociacaoEstrutural {
        Objects.requireNonNull(idCampo, "idCampo");
        Objects.requireNonNull(ordem, "ordem");
        // a ListaAssociacoes já reporta isto como erro de entrada; aqui é a garantia do invariante
        if (posicaoIndexador != null && aceitaNuloVazio) {
            throw new IllegalArgumentException("indexador não pode aceitar nulo ou vazio");
        }
    }
}
