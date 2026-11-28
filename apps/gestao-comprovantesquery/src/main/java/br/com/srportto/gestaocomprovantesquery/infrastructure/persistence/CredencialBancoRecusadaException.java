package br.com.srportto.gestaocomprovantesquery.infrastructure.persistence;

/**
 * O banco recusou a credencial da aplicação (SQLSTATE classe 28). É erro de configuração, não indisponibilidade:
 * tentar de novo não resolve, então vira 500 com log ERROR em vez de 503.
 *
 * <p>A mensagem cita só o SQLSTATE; usuário e senha nunca entram nela.
 */
public class CredencialBancoRecusadaException extends RuntimeException {

    public CredencialBancoRecusadaException(String sqlState, Throwable causa) {
        super("Banco recusou a credencial da aplicação (SQLSTATE " + sqlState + "): revisar configuração", causa);
    }
}
