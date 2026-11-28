package br.com.srportto.gestaocomprovantescommand.domain.model.template;

import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Ordem;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.PosicaoIndexador;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Validação da lista final de associações enviada no PUT (design D5), antes de qualquer acesso ao banco: até 200
 * itens; campo, ordem e indexador únicos na lista; indexador sem nulo; sem indexador no template variável. As
 * unicidades valem para a lista final, não para estados intermediários. A lista devolvida preserva a ordem de
 * entrada, para que um erro posterior (campo inexistente, 422) aponte o índice que o cliente enviou.
 */
public final class ListaAssociacoes {

    public static final int MAXIMO_ITENS = 200;

    private ListaAssociacoes() {
    }

    public static List<AssociacaoEstrutural> estrutural(Validacao validacao, List<EntradaAssociacao> itens) {
        return validar(validacao, itens, true, comum -> new AssociacaoEstrutural(comum.idCampo(),
                comum.ordem(), comum.aceitaNuloVazio(), comum.indexador(), comum.descricao()));
    }

    public static List<AssociacaoVariavel> variavel(Validacao validacao, List<EntradaAssociacao> itens) {
        return validar(validacao, itens, false, comum -> new AssociacaoVariavel(comum.idCampo(),
                comum.ordem(), comum.aceitaNuloVazio(), comum.descricao()));
    }

    /** Valores de um item já validados. */
    private record ItemValidado(IdCampo idCampo, Ordem ordem, boolean aceitaNuloVazio, PosicaoIndexador indexador,
            Descricao descricao) {
    }

    private static <A extends Associacao> List<A> validar(Validacao validacao, List<EntradaAssociacao> itens,
            boolean estrutural, Function<ItemValidado, A> construtor) {
        int marca = validacao.marca();
        if (itens == null) {
            validacao.erro("campos", "é obrigatório");
            return null;
        }
        if (itens.size() > MAXIMO_ITENS) {
            // não valida item a item: a lista inteira já é recusada e o volume de erros seria inútil
            validacao.erro("campos", "deve ter no máximo " + MAXIMO_ITENS + " itens");
            return null;
        }
        var validados = new ArrayList<ItemValidado>();
        for (int i = 0; i < itens.size(); i++) {
            validados.add(validarItem(validacao, "campos[" + i + "].", itens.get(i), estrutural));
        }
        conferirUnicos(validacao, validados, "idCampo", ItemValidado::idCampo);
        conferirUnicos(validacao, validados, "ordem", ItemValidado::ordem);
        if (estrutural) {
            conferirUnicos(validacao, validados, "posicaoIndexador", ItemValidado::indexador);
        }
        if (!validacao.semErrosDesde(marca)) {
            return null;
        }
        return validados.stream().map(construtor).toList();
    }

    /** Valida um item; devolve os valores que passaram (os recusados ficam nulos e já viraram erro). */
    private static ItemValidado validarItem(Validacao validacao, String prefixo, EntradaAssociacao entrada,
            boolean estrutural) {
        if (entrada == null) {
            validacao.erro(prefixo.substring(0, prefixo.length() - 1), "não pode ser nulo");
            return new ItemValidado(null, null, false, null, null);
        }
        IdCampo idCampo = validacao.valor(prefixo + "idCampo", () -> IdCampo.de(entrada.idCampo()));
        Ordem ordem = validacao.valor(prefixo + "ordem", () -> Ordem.de(entrada.ordem()));
        Boolean aceitaNulo = validacao.valor(prefixo + "aceitaNuloVazio",
                () -> Validacao.obrigatorio(entrada.aceitaNuloVazio()));
        PosicaoIndexador indexador = null;
        if (estrutural) {
            indexador = validacao.opcional(prefixo + "posicaoIndexador", entrada.posicaoIndexador(),
                    () -> new PosicaoIndexador(entrada.posicaoIndexador()));
            if (entrada.posicaoIndexador() != null && Boolean.TRUE.equals(aceitaNulo)) {
                validacao.erro(prefixo + "aceitaNuloVazio", "deve ser false quando há posicaoIndexador");
            }
        } else if (entrada.posicaoIndexador() != null) {
            validacao.erro(prefixo + "posicaoIndexador", "não se aplica ao template variável");
        }
        Descricao descricao = validacao.opcional(prefixo + "descricaoCampoTemplate",
                entrada.descricaoCampoTemplate(), () -> new Descricao(entrada.descricaoCampoTemplate()));
        return new ItemValidado(idCampo, ordem, Boolean.TRUE.equals(aceitaNulo), indexador, descricao);
    }

    /** Aponta todos os itens que compartilham o mesmo valor (nulos não contam: indexador nulo pode repetir). */
    private static void conferirUnicos(Validacao validacao, List<ItemValidado> itens, String propriedade,
            Function<ItemValidado, Object> extrator) {
        Map<Object, List<Integer>> indicesPorValor = new LinkedHashMap<>();
        for (int i = 0; i < itens.size(); i++) {
            Object valor = extrator.apply(itens.get(i));
            if (valor != null) {
                indicesPorValor.computeIfAbsent(valor, chave -> new ArrayList<>()).add(i);
            }
        }
        indicesPorValor.values().stream().filter(indices -> indices.size() > 1).forEach(indices -> {
            String itensRepetidos = indices.stream().map(i -> "campos[" + i + "]")
                    .collect(Collectors.joining(", "));
            indices.forEach(i -> validacao.erro("campos[" + i + "]." + propriedade,
                    propriedade + " repetido na lista (" + itensRepetidos + ")"));
        });
    }
}
