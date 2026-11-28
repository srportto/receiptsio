package br.com.srportto.gestaocomprovantescommand.domain.model.template;

import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Diferença entre a lista atual e a lista final de associações, por {@code idCampo} (design D5): campo novo é
 * inclusão; mesmo campo com outro valor é alteração; campo ausente da lista final é remoção. O adaptador aplica as
 * três partes numa transação; as constraints deferidas aceitam os estados intermediários.
 */
public record Diferenca<A extends Associacao>(List<A> incluir, List<A> alterar, List<IdCampo> remover) {

    public Diferenca {
        incluir = List.copyOf(incluir);
        alterar = List.copyOf(alterar);
        remover = List.copyOf(remover);
    }

    public static <A extends Associacao> Diferenca<A> calcular(List<A> atual, List<A> nova) {
        Map<IdCampo, A> atuaisPorCampo = atual.stream()
                .collect(Collectors.toMap(Associacao::idCampo, Function.identity()));
        var incluir = new ArrayList<A>();
        var alterar = new ArrayList<A>();
        for (A associacao : nova) {
            A existente = atuaisPorCampo.get(associacao.idCampo());
            if (existente == null) {
                incluir.add(associacao);
            } else if (!existente.equals(associacao)) {
                alterar.add(associacao);
            }
        }
        Set<IdCampo> camposFinais = nova.stream().map(Associacao::idCampo).collect(Collectors.toSet());
        List<IdCampo> remover = atual.stream().map(Associacao::idCampo)
                .filter(idCampo -> !camposFinais.contains(idCampo)).toList();
        return new Diferenca<>(incluir, alterar, remover);
    }

    public boolean vazia() {
        return incluir.isEmpty() && alterar.isEmpty() && remover.isEmpty();
    }
}
