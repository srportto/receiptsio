package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ConflitoNoBancoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ExcecaoDeDominio;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ReferenciaInexistenteException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.VersaoDesatualizadaException;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.ErroValidacao;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;
import jakarta.persistence.OptimisticLockException;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.hibernate.StaleStateException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Porta {@link Transacao} com {@link TransactionTemplate}: commit ao fim do trabalho, rollback em exceção. Também é
 * o ponto que traduz falhas do banco para o domínio (design D9), inclusive as que só aparecem no commit, como a
 * violação de unicidade deferida (design D5): 23505/23514 → 409, 23503 → 422, lock otimista → 412. O resto (tempo
 * de lock/consulta esgotado, banco fora) segue para o tratador central, que responde 503.
 */
@Component
class TransacaoSpring implements Transacao {

    private static final Logger LOG = LoggerFactory.getLogger(TransacaoSpring.class);

    /** Prazo total de cada transação (s), o mesmo do statement_timeout da conexão (design D8). */
    static final int PRAZO_SEGUNDOS = 5;

    private final TransactionTemplate escrita;
    private final TransactionTemplate leitura;

    TransacaoSpring(PlatformTransactionManager gerenciador) {
        this.escrita = new TransactionTemplate(gerenciador);
        this.leitura = new TransactionTemplate(gerenciador);
        this.leitura.setReadOnly(true);
        // prazo total da transação, alinhado ao statement_timeout: várias consultas curtas não somam mais que isso
        this.escrita.setTimeout(PRAZO_SEGUNDOS);
        this.leitura.setTimeout(PRAZO_SEGUNDOS);
    }

    @Override
    public <T> T executar(Supplier<T> trabalho) {
        return rodar(escrita, trabalho);
    }

    @Override
    public <T> T consultar(Supplier<T> consulta) {
        return rodar(leitura, consulta);
    }

    /**
     * Com a conexão morta (banco caiu), o rollback também falha e o JpaTransactionManager lança só a falha do
     * rollback ("Connection is closed", sem SQLSTATE), descartando a original. Guardar a falha do trabalho preserva a
     * causa que explica o problema (I/O, 08006 → 503); a do rollback só vale quando não houve falha antes (commit).
     */
    private static <T> T rodar(TransactionTemplate modelo, Supplier<T> trabalho) {
        var falhaDoTrabalho = new AtomicReference<RuntimeException>();
        try {
            return modelo.execute(status -> {
                try {
                    return trabalho.get();
                } catch (RuntimeException falha) {
                    falhaDoTrabalho.set(falha);
                    throw falha;
                }
            });
        } catch (RuntimeException falha) {
            throw traduzir(falhaDoTrabalho.get() != null ? falhaDoTrabalho.get() : falha);
        }
    }

    static RuntimeException traduzir(RuntimeException falha) {
        if (falha instanceof ExcecaoDeDominio) {
            return falha;
        }
        for (Throwable causa = falha; causa != null; causa = causa.getCause()) {
            if (causa instanceof OptimisticLockingFailureException || causa instanceof OptimisticLockException
                    || causa instanceof StaleStateException) {
                return new VersaoDesatualizadaException();
            }
            if (causa instanceof SQLException sql && sql.getSQLState() != null) {
                RuntimeException traduzida = porSqlState(sql);
                if (traduzida != null) {
                    // constraint e mensagem do banco só no log, nunca na resposta
                    LOG.info("Gravação recusada pelo banco: SQLSTATE {} - {}", sql.getSQLState(), sql.getMessage());
                    return traduzida;
                }
            }
        }
        return falha;
    }

    private static RuntimeException porSqlState(SQLException sql) {
        return switch (sql.getSQLState()) {
            case "23505", "23514" -> new ConflitoNoBancoException();
            case "23503" -> new ReferenciaInexistenteException(
                    List.of(new ErroValidacao("corpo", "referência a recurso inexistente")));
            default -> null;
        };
    }
}
