package br.com.srportto.gestaocomprovantesquery.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantesquery.domain.exception.CatalogoIndisponivelException;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.TransactionTimedOutException;

/**
 * Classificação das falhas do banco no adaptador: só indisponibilidade de fato vira 503; credencial recusada é
 * erro de configuração (500) e falha de transação que não é indisponibilidade segue como está (500).
 */
class ClassificacaoFalhaBancoTest {

    private static void falhaCom(RuntimeException erro) {
        CatalogoModelosJdbc.executar(() -> {
            throw erro;
        });
    }

    /** A forma real do pool esgotado/banco fora: Hikari dá timeout com o SQLSTATE da última falha de conexão. */
    private static CannotCreateTransactionException semConexao(String sqlState) {
        var hikari = new SQLTransientConnectionException("pool - Connection is not available", sqlState,
                new SQLException("falha do driver", sqlState));
        return new CannotCreateTransactionException("Could not open JDBC Connection for transaction", hikari);
    }

    @Test
    @DisplayName("Sem conexão (08001), timeout de consulta e prazo da transação vencido viram indisponível (503)")
    void indisponibilidade() {
        assertThrows(CatalogoIndisponivelException.class, () -> falhaCom(semConexao("08001")));
        assertThrows(CatalogoIndisponivelException.class, () -> falhaCom(semConexao(null)));
        assertThrows(CatalogoIndisponivelException.class, () -> falhaCom(new QueryTimeoutException("timeout")));
        assertThrows(CatalogoIndisponivelException.class,
                () -> falhaCom(new TransactionTimedOutException("prazo vencido")));
        assertThrows(CatalogoIndisponivelException.class,
                () -> falhaCom(new CannotGetJdbcConnectionException("sem conexão", new SQLException("x", "08006"))));
    }

    @Test
    @DisplayName("Credencial recusada (SQLSTATE classe 28) não é indisponibilidade: vira erro de configuração")
    void credencialRecusada() {
        var erro = assertThrows(CredencialBancoRecusadaException.class, () -> falhaCom(semConexao("28P01")));
        assertTrue(erro.getMessage().contains("28P01"), erro.getMessage());
        assertThrows(CredencialBancoRecusadaException.class,
                () -> falhaCom(new CannotGetJdbcConnectionException("sem conexão", new SQLException("x", "28000"))));
    }

    @Test
    @DisplayName("Falha de transação que não é indisponibilidade (ex.: commit) segue como está e vira 500")
    void outraFalhaDeTransacao() {
        var commit = new TransactionSystemException("Could not commit JDBC transaction");
        assertSame(commit, assertThrows(TransactionSystemException.class, () -> falhaCom(commit)));
    }
}
