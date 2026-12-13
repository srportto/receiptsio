package br.com.srportto.gestaocomprovantescommand.domain.port.out;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;

/**
 * Representa o recurso recém-criado como a resposta HTTP do contrato (status 201, Location, ETag e corpo JSON). O caso
 * de uso pode trocar o status (a publicação responde 200 sem Location).
 * Implementada na borda web (que conhece DTOs e JSON); o caso de uso a chama dentro da transação para gravar a
 * resposta junto da chave de idempotência e devolvê-la igual no replay.
 */
@FunctionalInterface
public interface RepresentacaoCriacao<R> {

    RespostaCriacao representar(R criado);
}
