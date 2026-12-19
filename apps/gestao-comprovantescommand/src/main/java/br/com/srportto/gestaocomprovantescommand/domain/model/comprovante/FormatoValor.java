package br.com.srportto.gestaocomprovantescommand.domain.model.comprovante;

import br.com.srportto.gestaocomprovantescommand.domain.model.valor.TipoDado;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

/**
 * Formato aceito por {@link TipoDado} na emissão de comprovante (design D1). O valor é só VALIDADO, nunca convertido:
 * quem chama grava o valor como veio. Sem framework: expressões regulares e {@code java.time}.
 *
 * <p>As expressões são lineares (sem agrupamento aninhado com quantificador), então um texto de 64 KB não causa
 * retrocesso catastrófico.
 */
final class FormatoValor {

    /** Maior inteiro exato em ponto flutuante de 64 bits (2^53 − 1): acima disso o portal arredonda em silêncio (Q1). */
    private static final BigInteger LIMITE_INTEIRO = BigInteger.valueOf(9007199254740991L);

    private static final Pattern DECIMAL = Pattern.compile("-?(0|[1-9][0-9]*)(\\.[0-9]+)?");
    private static final Pattern DATA = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}");
    private static final Pattern DATA_HORA = Pattern.compile(
            "[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(\\.[0-9]{1,9})?(Z|[+-][0-9]{2}:[0-9]{2})");
    private static final Pattern UUID = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private FormatoValor() {
    }

    /** Diz se o valor (não nulo) tem o formato do tipo. A exaustividade do switch garante regra para tipo novo. */
    static boolean aceita(TipoDado tipo, Object valor) {
        return switch (tipo) {
            case TEXTO -> valor instanceof String;
            case INTEIRO -> inteiroNaFaixa(valor);
            case DECIMAL -> valor instanceof String texto && DECIMAL.matcher(texto).matches();
            case DATA -> valor instanceof String texto && dataExistente(texto);
            case DATA_HORA -> valor instanceof String texto && instanteValido(texto);
            case BOOLEANO -> valor instanceof Boolean;
            case UUID -> valor instanceof String texto && UUID.matcher(texto).matches();
        };
    }

    /** Mensagem do formato esperado, usada quando {@link #aceita} recusa o valor. */
    static String esperado(TipoDado tipo) {
        return switch (tipo) {
            case TEXTO -> "deve ser texto";
            case INTEIRO -> "deve ser um número inteiro entre -9007199254740991 e 9007199254740991";
            case DECIMAL -> "deve ser texto decimal com ponto, sem expoente nem separador de milhar (ex.: \"150.00\")";
            case DATA -> "deve ser uma data existente no formato aaaa-mm-dd";
            case DATA_HORA -> "deve ser data e hora ISO 8601 com segundos e fuso (ex.: 2026-12-19T14:30:00-03:00)";
            case BOOLEANO -> "deve ser true ou false";
            case UUID -> "deve ser um UUID na forma 8-4-4-4-12";
        };
    }

    /** Inteiro JSON (Integer, Long ou BigInteger) dentro de ±(2^53 − 1). */
    private static boolean inteiroNaFaixa(Object valor) {
        BigInteger inteiro;
        if (valor instanceof Integer numero) {
            inteiro = BigInteger.valueOf(numero);
        } else if (valor instanceof Long numero) {
            inteiro = BigInteger.valueOf(numero);
        } else if (valor instanceof BigInteger numero) {
            inteiro = numero;
        } else {
            return false;
        }
        return inteiro.abs().compareTo(LIMITE_INTEIRO) <= 0;
    }

    /** Forma aaaa-mm-dd com data existente: a expressão fixa os dígitos e o {@code LocalDate} recusa 2026-02-30. */
    private static boolean dataExistente(String texto) {
        if (!DATA.matcher(texto).matches()) {
            return false;
        }
        try {
            LocalDate.parse(texto);
            return true;
        } catch (DateTimeParseException erro) {
            return false;
        }
    }

    /** Forma ISO 8601 com fuso obrigatório e instante existente: a expressão exige segundos e o fuso. */
    private static boolean instanteValido(String texto) {
        if (!DATA_HORA.matcher(texto).matches()) {
            return false;
        }
        try {
            OffsetDateTime.parse(texto);
            return true;
        } catch (DateTimeParseException erro) {
            return false;
        }
    }
}
