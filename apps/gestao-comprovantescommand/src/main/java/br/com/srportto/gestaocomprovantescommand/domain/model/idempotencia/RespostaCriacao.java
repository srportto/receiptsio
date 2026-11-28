package br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia;

/**
 * Resposta de um POST de criação já representada (status, {@code Location}, {@code ETag} e corpo JSON), na forma em
 * que é gravada junto da chave e devolvida igual no replay. {@code etag} é nulo para recurso sem ETag (campo).
 */
public record RespostaCriacao(int status, String location, String etag, String corpo) {
}
