package br.com.srportto.gestaocomprovantesquery.infrastructure.persistence;

import br.com.srportto.gestaocomprovantesquery.domain.exception.CatalogoIndisponivelException;
import java.sql.SQLException;
import java.time.Duration;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionTimedOutException;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Leitura do catálogo comum aos adaptadores JDBC: todas as consultas de uma requisição rodam numa única transação
 * somente leitura com prazo, e as falhas de disponibilidade viram exceção de domínio.
 */
@Component
public class LeituraCatalogo {

    /** SQLSTATE classe 28: autorização/credencial recusada (ex.: 28P01, senha inválida). */
    private static final String CLASSE_CREDENCIAL_RECUSADA = "28";

    private final TransactionTemplate leitura;

    /**
     * @param prazoLeitura prazo total de uma leitura (todas as consultas da requisição juntas). Vem do mesmo
     *     {@code spring.jdbc.template.query-timeout}: com prazo na transação, o Spring usa o tempo restante dela
     *     NO LUGAR do query-timeout (não o menor dos dois), então dois valores distintos fariam um anular o outro.
     */
    public LeituraCatalogo(PlatformTransactionManager transacoes,
            @Value("${spring.jdbc.template.query-timeout:5s}") Duration prazoLeitura) {
        this.leitura = new TransactionTemplate(transacoes);
        this.leitura.setReadOnly(true);
        // Sem prazo na transação, duas consultas lentas somariam até 2x o query-timeout. Com prazo, cada consulta
        // recebe o que resta dele e, vencido, a seguinte nem é enviada (TransactionTimedOutException).
        this.leitura.setTimeout((int) Math.max(1, prazoLeitura.toSeconds()));
    }

    /** Roda a leitura na transação somente leitura com prazo, traduzindo as falhas de disponibilidade. */
    public <T> T ler(Supplier<T> consultas) {
        return executar(() -> leitura.execute(status -> consultas.get()));
    }

    /**
     * Escapa os metacaracteres do LIKE/ILIKE para que {@code %} e {@code _} do usuário sejam literais (uso com
     * {@code ESCAPE '\\'} no SQL). A barra invertida vai primeiro, senão escaparia as barras que os outros passos
     * acrescentam.
     */
    static String escaparLike(String termo) {
        return termo.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /**
     * Traduz falha de disponibilidade (sem conexão, pool esgotado, consulta ou prazo da transação vencidos) em
     * exceção de domínio (503). Credencial recusada é erro de configuração (500, ERROR). Erro de SQL, de dado ou
     * de transação que não seja indisponibilidade (ex.: falha no commit) segue como está e vira 500 na borda.
     */
    static <T> T executar(Supplier<T> consulta) {
        try {
            return consulta.get();
        } catch (TransientDataAccessException | DataAccessResourceFailureException
                | CannotCreateTransactionException | TransactionTimedOutException e) {
            String credencialRecusada = sqlStateDeCredencialRecusada(e);
            if (credencialRecusada != null) {
                throw new CredencialBancoRecusadaException(credencialRecusada, e);
            }
            throw new CatalogoIndisponivelException(e);
        }
    }

    /** SQLSTATE da classe 28 em qualquer ponto da cadeia de causas, ou null se não houver. */
    private static String sqlStateDeCredencialRecusada(Throwable erro) {
        for (Throwable atual = erro; atual != null; atual = atual.getCause()) {
            if (atual instanceof SQLException sql && sql.getSQLState() != null
                    && sql.getSQLState().startsWith(CLASSE_CREDENCIAL_RECUSADA)) {
                return sql.getSQLState();
            }
        }
        return null;
    }
}
