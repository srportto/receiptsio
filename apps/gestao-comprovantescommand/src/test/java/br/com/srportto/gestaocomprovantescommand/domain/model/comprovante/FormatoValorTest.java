package br.com.srportto.gestaocomprovantescommand.domain.model.comprovante;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.domain.model.valor.TipoDado;
import java.math.BigInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Formato por {@code tipoDado} (design D1): cada caso aceito ou recusado, com o valor exato do contrato. */
class FormatoValorTest {

    @ParameterizedTest(name = "INTEIRO aceita {0}")
    @ValueSource(longs = {0L, 9007199254740991L, -9007199254740991L})
    @DisplayName("INTEIRO aceita dentro de ±(2^53 − 1)")
    void inteiroAceito(long valor) {
        assertTrue(FormatoValor.aceita(TipoDado.INTEIRO, valor));
    }

    @ParameterizedTest(name = "INTEIRO recusa {0}")
    @ValueSource(longs = {9007199254740992L, -9007199254740992L})
    @DisplayName("INTEIRO recusa Long fora de ±(2^53 − 1)")
    void inteiroRecusadoLong(long valor) {
        assertFalse(FormatoValor.aceita(TipoDado.INTEIRO, valor));
    }

    @ParameterizedTest(name = "INTEIRO recusa BigInteger {0}")
    @ValueSource(strings = {"9223372036854775808", "-9007199254740992"})
    @DisplayName("INTEIRO recusa BigInteger fora da faixa")
    void inteiroRecusadoBigInteger(String valor) {
        assertFalse(FormatoValor.aceita(TipoDado.INTEIRO, new BigInteger(valor)));
    }

    @ParameterizedTest(name = "DECIMAL aceita \"{0}\"")
    @ValueSource(strings = {"0", "-0.50", "150.00"})
    @DisplayName("DECIMAL aceita texto decimal com ponto, sem expoente, sinal, separador ou zero à esquerda")
    void decimalAceito(String valor) {
        assertTrue(FormatoValor.aceita(TipoDado.DECIMAL, valor));
    }

    @ParameterizedTest(name = "DECIMAL recusa \"{0}\"")
    @ValueSource(strings = {"", "abc", "1,5", "1e3", "+1", "007", "1.", ".5", " 1"})
    @DisplayName("DECIMAL recusa vazio, letras, vírgula, expoente, sinal +, zero à esquerda e formas incompletas")
    void decimalRecusado(String valor) {
        assertFalse(FormatoValor.aceita(TipoDado.DECIMAL, valor));
    }

    @ParameterizedTest(name = "DATA aceita \"{0}\"")
    @ValueSource(strings = {"2028-02-29"})
    @DisplayName("DATA aceita uma data existente, inclusive 29 de fevereiro de ano bissexto")
    void dataAceita(String valor) {
        assertTrue(FormatoValor.aceita(TipoDado.DATA, valor));
    }

    @ParameterizedTest(name = "DATA recusa \"{0}\"")
    @NullAndEmptySource
    @ValueSource(strings = {"2026-02-30", "19/12/2026", "+12026-01-01"})
    @DisplayName("DATA recusa data inexistente, outro formato, ano com sinal e vazio")
    void dataRecusada(String valor) {
        assertFalse(FormatoValor.aceita(TipoDado.DATA, valor));
    }

    @ParameterizedTest(name = "DATA_HORA aceita \"{0}\"")
    @ValueSource(strings = {"2026-12-19T14:30:00Z", "2026-12-19T14:30:00-03:00", "2026-12-19T14:30:00.123-03:00"})
    @DisplayName("DATA_HORA aceita Z, offset e fração de segundo")
    void dataHoraAceita(String valor) {
        assertTrue(FormatoValor.aceita(TipoDado.DATA_HORA, valor));
    }

    @ParameterizedTest(name = "DATA_HORA recusa \"{0}\"")
    @ValueSource(strings = {"ontem", "2026-12-19T10:30:00", "2026-12-19T10:30-03:00", "2026-12-19T25:00:00Z"})
    @DisplayName("DATA_HORA recusa texto livre, sem fuso, sem segundos e hora inexistente")
    void dataHoraRecusada(String valor) {
        assertFalse(FormatoValor.aceita(TipoDado.DATA_HORA, valor));
    }

    @ParameterizedTest(name = "UUID aceita \"{0}\"")
    @CsvSource({
            "019ac9a0-7b1e-7c3d-9f00-0000000000e1",
            "019AC9A0-7B1E-7C3D-9F00-0000000000E1"})
    @DisplayName("UUID aceita a forma 8-4-4-4-12 em minúsculas e em maiúsculas")
    void uuidAceito(String valor) {
        assertTrue(FormatoValor.aceita(TipoDado.UUID, valor));
    }

    @ParameterizedTest(name = "UUID recusa \"{0}\"")
    @ValueSource(strings = {"1-1-1-1-1", "nao-uuid"})
    @DisplayName("UUID recusa forma que não é 8-4-4-4-12 hexadecimal")
    void uuidRecusado(String valor) {
        assertFalse(FormatoValor.aceita(TipoDado.UUID, valor));
    }

    @Test
    @DisplayName("BOOLEANO recusa texto e TEXTO recusa booleano")
    void tipoJsonErrado() {
        assertTrue(FormatoValor.aceita(TipoDado.BOOLEANO, Boolean.FALSE));
        assertFalse(FormatoValor.aceita(TipoDado.BOOLEANO, "sim"));
        assertFalse(FormatoValor.aceita(TipoDado.TEXTO, Boolean.TRUE));
    }
}
