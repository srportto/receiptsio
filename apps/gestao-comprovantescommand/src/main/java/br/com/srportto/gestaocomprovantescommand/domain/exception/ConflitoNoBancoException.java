package br.com.srportto.gestaocomprovantescommand.domain.exception;

/**
 * O banco recusou a gravação por unicidade ou regra não antecipada pela aplicação (SQLSTATE 23505 ou 23514): em
 * geral uma corrida com outro cliente, ou um trigger de imutabilidade (design D4, D9). Vira 409; o detalhe técnico
 * (constraint, SQL) fica só no log.
 */
public final class ConflitoNoBancoException extends ConflitoException {

    public ConflitoNoBancoException() {
        super("A operação conflita com o estado atual do catálogo; consulte o recurso e tente novamente");
    }
}
