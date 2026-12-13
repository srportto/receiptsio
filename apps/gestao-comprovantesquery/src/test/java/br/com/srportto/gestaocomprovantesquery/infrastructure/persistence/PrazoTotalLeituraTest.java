package br.com.srportto.gestaocomprovantesquery.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantesquery.BancoDeTeste;
import br.com.srportto.gestaocomprovantesquery.domain.exception.CatalogoIndisponivelException;
import br.com.srportto.gestaocomprovantesquery.domain.model.ConsultaModelos;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.TransactionTimedOutException;

/**
 * Prazo total por requisição de leitura (5 s): a listagem faz duas consultas e o query-timeout de 5 s vale por
 * consulta; sem prazo na transação, duas consultas lentas somariam até 10 s. Aqui a primeira consulta demora mais
 * que o prazo inteiro e a segunda não chega a ser executada: a requisição falha como indisponível (503).
 */
class PrazoTotalLeituraTest {

    private static final long ATRASO_PRIMEIRA_CONSULTA_MS = 5_500;

    /** Executa o método no alvo, devolvendo a exceção original (sem o embrulho da reflexão). */
    private static Object repassar(Object alvo, java.lang.reflect.Method metodo, Object[] argumentos)
            throws Throwable {
        try {
            return metodo.invoke(alvo, argumentos);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    /** DataSource real cujo primeiro executeQuery atrasa antes de ir ao banco; conta as consultas executadas. */
    private static DataSource comPrimeiraConsultaLenta(DataSource real, AtomicInteger consultas) {
        InvocationHandler fonte = (proxy, metodo, args) -> {
            Object resultado = repassar(real, metodo, args);
            if (resultado instanceof Connection conexao) {
                return Proxy.newProxyInstance(PrazoTotalLeituraTest.class.getClassLoader(),
                        new Class<?>[] {Connection.class}, (p, m, a) -> {
                            Object r = repassar(conexao, m, a);
                            return r instanceof PreparedStatement ps ? lenta(ps, consultas) : r;
                        });
            }
            return resultado;
        };
        return (DataSource) Proxy.newProxyInstance(PrazoTotalLeituraTest.class.getClassLoader(),
                new Class<?>[] {DataSource.class}, fonte);
    }

    private static PreparedStatement lenta(PreparedStatement ps, AtomicInteger consultas) {
        return (PreparedStatement) Proxy.newProxyInstance(PrazoTotalLeituraTest.class.getClassLoader(),
                new Class<?>[] {PreparedStatement.class}, (p, m, a) -> {
                    if (m.getName().equals("executeQuery") && consultas.incrementAndGet() == 1) {
                        Thread.sleep(ATRASO_PRIMEIRA_CONSULTA_MS);
                    }
                    return repassar(ps, m, a);
                });
    }

    /** Sobe o banco compartilhado fora do @Timeout do teste (a primeira subida leva dezenas de segundos). */
    @BeforeAll
    static void subirBanco() {
        BancoDeTeste.urlJdbc();
    }

    @Test
    @Timeout(30)
    @DisplayName("Listagem cujas consultas somadas passam de 5 s falha como indisponível e não roda a segunda consulta")
    void prazoTotalDaListagem() {
        var consultas = new AtomicInteger();
        DataSource dataSource = comPrimeiraConsultaLenta(BancoDeTeste.dataSourceLeitura(), consultas);
        var jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.setQueryTimeout(5); // o mesmo spring.jdbc.template.query-timeout da aplicação
        var adaptador = new CatalogoModelosJdbc(JdbcClient.create(jdbcTemplate),
                new LeituraCatalogo(new DataSourceTransactionManager(dataSource), Duration.ofSeconds(5)));

        var erro = assertThrows(CatalogoIndisponivelException.class,
                () -> adaptador.listar(ConsultaModelos.de(null, null, null, null, null)));

        assertInstanceOf(TransactionTimedOutException.class, erro.getCause());
        assertEquals(1, consultas.get(), "a contagem não deveria rodar depois do prazo vencido");
        assertTrue(erro.getCause().getMessage().contains("deadline"), erro.getCause().getMessage());
    }
}
