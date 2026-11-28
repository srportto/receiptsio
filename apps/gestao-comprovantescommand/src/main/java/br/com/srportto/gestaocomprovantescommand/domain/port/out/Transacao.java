package br.com.srportto.gestaocomprovantescommand.domain.port.out;

import java.util.function.Supplier;

/**
 * Fronteira transacional dos casos de uso, que não carregam anotação de framework. O adaptador (TransactionTemplate)
 * confirma ao fim do trabalho e desfaz tudo se ele lançar exceção: chave de idempotência inclusive (design D6).
 */
public interface Transacao {

    <T> T executar(Supplier<T> trabalho);

    /** Transação somente leitura (sem dirty checking). */
    <T> T consultar(Supplier<T> leitura);
}
