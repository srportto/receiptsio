package br.com.srportto.gestaocomprovantescommand.domain.model.template;

import br.com.srportto.gestaocomprovantescommand.domain.model.campo.Campo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Nomes de campo ambíguos na união dos templates de um modelo (design D5). Ambíguo é haver dois {@code idCampo}
 * DIFERENTES com o mesmo nome, sem diferenciar maiúsculas de minúsculas (a mesma comparação da unicidade do
 * catálogo). O mesmo campo nos dois templates não é ambíguo: vale a associação do estrutural.
 */
public final class NomesAmbiguos {

    private NomesAmbiguos() {
    }

    /** Nomes ambíguos na união dos dois templates, em minúsculas, ordenados e sem repetição. */
    public static List<String> de(TemplateEstrutural estrutural, TemplateVariavel variavel,
            Map<IdCampo, Campo> campos) {
        Set<IdCampo> ids = new HashSet<>();
        if (estrutural != null) {
            ids.addAll(estrutural.idsCampos());
        }
        if (variavel != null) {
            ids.addAll(variavel.idsCampos());
        }
        // nome em minúsculas -> idCampo distintos que o têm; campo ausente do mapa não entra na conta
        var porNome = new TreeMap<String, Set<IdCampo>>();
        for (IdCampo id : ids) {
            Campo campo = campos.get(id);
            if (campo != null) {
                String nome = campo.nomeCampo().valor().toLowerCase(Locale.ROOT);
                porNome.computeIfAbsent(nome, chave -> new HashSet<>()).add(id);
            }
        }
        var ambiguos = new TreeSet<String>();
        porNome.forEach((nome, idsDoNome) -> {
            if (idsDoNome.size() > 1) {
                ambiguos.add(nome);
            }
        });
        return List.copyOf(ambiguos);
    }
}
