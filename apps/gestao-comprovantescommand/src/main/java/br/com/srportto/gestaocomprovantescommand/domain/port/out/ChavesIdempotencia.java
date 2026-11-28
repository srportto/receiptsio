package br.com.srportto.gestaocomprovantescommand.domain.port.out;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ChaveIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ReservaChave;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;

/**
 * Porta de saída das chaves de idempotência ({@code catalogo.chave_idempotencia}, PK {@code (rota, chave)}). As duas
 * operações rodam na mesma transação da criação (design D6):
 * <ol>
 *   <li>{@link #reservar}: {@code INSERT ... ON CONFLICT (rota, chave) DO NOTHING} com o hash; uma linha inserida
 *       devolve {@link ReservaChave.Nova}; zero linhas, um {@code SELECT} da linha existente devolve
 *       {@link ReservaChave.Existente}. Requisição simultânea com a mesma chave espera no INSERT (pela PK) até a
 *       primeira confirmar, limitada pelo {@code lock_timeout};</li>
 *   <li>{@link #gravarResposta}: {@code UPDATE} de status, location e corpo na linha reservada.</li>
 * </ol>
 * Erro de negócio desfaz a transação e, com ela, a reserva: o retry reavalia do zero.
 */
public interface ChavesIdempotencia {

    ReservaChave reservar(ChaveIdempotencia chave, String hashCorpo);

    void gravarResposta(ChaveIdempotencia chave, RespostaCriacao resposta);
}
