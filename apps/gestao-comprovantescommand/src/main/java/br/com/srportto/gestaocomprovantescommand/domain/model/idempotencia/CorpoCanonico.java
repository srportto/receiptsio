package br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia;

import java.util.Collection;
import java.util.Comparator;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Forma canônica de um corpo de criação já validado: propriedades em ordem fixa, ausente e nulo iguais. Duas
 * requisições que pedem a mesma coisa (espaços, ordem das chaves ou {@code "descricao": null} explícito) têm a mesma
 * forma e, portanto, o mesmo hash de idempotência.
 */
public interface CorpoCanonico {

    String canonico();

    /** Monta {@code {"chave":valor,...}} na ordem dada; textos escapados, número e booleano literais, nulo = null. */
    static String objeto(Object... chavesEValores) {
        if (chavesEValores.length % 2 != 0) {
            throw new IllegalArgumentException("pares chave/valor incompletos");
        }
        var texto = new StringBuilder("{");
        for (int i = 0; i < chavesEValores.length; i += 2) {
            if (i > 0) {
                texto.append(',');
            }
            texto.append(literal(chavesEValores[i])).append(':').append(literal(chavesEValores[i + 1]));
        }
        return texto.append('}').toString();
    }

    private static String literal(Object valor) {
        return switch (valor) {
            case null -> "null";
            case Number numero -> numero.toString();
            case Boolean booleano -> booleano.toString();
            case CorpoCanonico corpo -> corpo.canonico();
            case Collection<?> itens -> itens.stream().map(CorpoCanonico::literal)
                    .collect(Collectors.joining(",", "[", "]"));
            // mapas (ex.: valores do comprovante) com as chaves ordenadas: a mesma emissão em ordens diferentes
            // de chaves gera o mesmo hash
            case Map<?, ?> mapa -> mapa.entrySet().stream()
                    .sorted(Comparator.comparing(entrada -> String.valueOf(entrada.getKey())))
                    .map(entrada -> literal(entrada.getKey()) + ":" + literal(entrada.getValue()))
                    .collect(Collectors.joining(",", "{", "}"));
            default -> '"' + valor.toString().replace("\\", "\\\\").replace("\"", "\\\"") + '"';
        };
    }
}
