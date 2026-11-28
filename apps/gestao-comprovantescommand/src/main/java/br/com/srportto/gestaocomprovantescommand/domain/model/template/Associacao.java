package br.com.srportto.gestaocomprovantescommand.domain.model.template;

import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Ordem;

/** Associação de um campo a um template; o template é a raiz que guarda a lista (design D1). */
public sealed interface Associacao permits AssociacaoEstrutural, AssociacaoVariavel {

    IdCampo idCampo();

    Ordem ordem();

    boolean aceitaNuloVazio();

    /** Descrição do campo neste template; nula = vale a {@code descricaoBase} do campo. */
    Descricao descricaoCampoTemplate();
}
