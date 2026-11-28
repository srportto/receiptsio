package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.ConnectException;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.CannotCreateTransactionException;

/**
 * Classificação 503 × 500 do tratador central (D9), por SQLSTATE e pelo tipo da falha, inclusive embrulhada como o
 * Hibernate e o Spring entregam. Cobre os estados difíceis de provocar no banco real (deadlock, serialização).
 */
class ClassificacaoFalhaBancoTest {

    private static RuntimeException embrulhada(SQLException causa) {
        return new RuntimeException("falha na transação", new IllegalStateException("hibernate", causa));
    }

    @ParameterizedTest(name = "SQLSTATE {0} → 503? {1}")
    @CsvSource({
            "40P01, true",   // deadlock
            "40001, true",   // falha de serialização
            "55P03, true",   // lock_timeout
            "57014, true",   // statement_timeout
            "08001, true",   // conexão recusada
            "08006, true",   // conexão perdida
            "53300, true",   // conexões esgotadas no servidor
            "28P01, false",  // senha recusada: configuração, não indisponibilidade
            "28000, false",
            "23505, false",  // unicidade: tratada como 409 antes de chegar aqui
            "42P01, false"}) // tabela inexistente: defeito, 500
    void porSqlState(String estado, boolean indisponivel) {
        assertEquals(indisponivel, ApiExceptionHandler.indisponibilidade(embrulhada(new SQLException("x", estado))));
    }

    @Test
    @DisplayName("Pool esgotado, conexão recusada e falha ao abrir transação: 503; credencial dentro delas: 500")
    void porTipo() {
        assertEquals(true, ApiExceptionHandler.indisponibilidade(
                new CannotCreateTransactionException("x", new SQLTransientConnectionException("pool esgotado"))));
        assertEquals(true, ApiExceptionHandler.indisponibilidade(new RuntimeException(new ConnectException("x"))));
        assertEquals(false, ApiExceptionHandler.indisponibilidade(
                new CannotCreateTransactionException("x", new SQLException("senha", "28P01"))));
        assertEquals(false, ApiExceptionHandler.indisponibilidade(new IllegalStateException("qualquer")));
        // prazo total da transação (5 s) estourado antes de uma consulta: 503, como o statement_timeout
        assertEquals(true, ApiExceptionHandler.indisponibilidade(
                new org.springframework.transaction.TransactionTimedOutException("prazo da transação")));
    }

    @Test
    @DisplayName("Conexão morta: o rollback falha sem SQLSTATE, mas a falha original (08006) decide 503")
    void rollbackFalhoComConexaoMorta() {
        var rollback = new org.springframework.transaction.TransactionSystemException("Unable to rollback",
                new SQLException("Connection is closed"));
        rollback.initApplicationException(embrulhada(new SQLException("I/O error", "08006")));
        assertEquals(true, ApiExceptionHandler.indisponibilidade(rollback));
    }
}
