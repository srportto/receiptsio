package br.com.srportto.gestaocomprovantescommand.domain.model;

import java.util.function.Function;

/**
 * Uma propriedade de JSON Merge Patch (RFC 7396): ausente no corpo = {@link Mantem}; presente = {@link Define}, cujo
 * valor pode ser {@code null} (limpar/desvincular). Distingue "não mexer" de "definir como nulo", o que
 * {@code Optional} não faz.
 */
public sealed interface Alteracao<T> {

    record Mantem<T>() implements Alteracao<T> {
    }

    record Define<T>(T valor) implements Alteracao<T> {
    }

    static <T> Alteracao<T> mantem() {
        return new Mantem<>();
    }

    static <T> Alteracao<T> define(T valor) {
        return new Define<>(valor);
    }

    /** Valor resultante: o atual quando ausente, o novo (inclusive nulo) quando presente. */
    default T aplicar(T atual) {
        return switch (this) {
            case Mantem<T> mantem -> atual;
            case Define<T> define -> define.valor();
        };
    }

    default boolean presente() {
        return this instanceof Define<T>;
    }

    /** Valor novo quando presente; {@code null} quando ausente ou quando o pedido é limpar. */
    default T novoValor() {
        return this instanceof Define<T>(var valor) ? valor : null;
    }

    /** Presente e nulo: pedido de limpar o valor. */
    default boolean limpa() {
        return this instanceof Define<T>(var valor) && valor == null;
    }

    /** Converte o valor presente e não nulo; ausência e nulo se preservam. */
    default <R> Alteracao<R> converter(Function<T, R> conversao) {
        return switch (this) {
            case Mantem<T> mantem -> mantem();
            case Define<T>(var valor) -> define(valor == null ? null : conversao.apply(valor));
        };
    }
}
