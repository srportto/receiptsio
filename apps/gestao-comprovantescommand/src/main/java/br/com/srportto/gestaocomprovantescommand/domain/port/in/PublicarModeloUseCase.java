package br.com.srportto.gestaocomprovantescommand.domain.port.in;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;

/**
 * POST /modelos/{idModelo}/versoes/{versao}/publicacao (idempotente, chave escopada pela rota com o path, hash = If-Match):
 * leva o RASCUNHO a ATIVO numa transação, marcando como PUBLICADO os templates ainda em RASCUNHO. Outras versões do
 * mesmo idModelo não mudam.
 */
public interface PublicarModeloUseCase {

    /** Resposta 200 com o modelo publicado e o ETag novo (sem Location). */
    RespostaCriacao publicar(Comando comando);

    /** {@code versaoEsperada}: versão do If-Match (a borda web responde 428 quando ele falta). */
    record Comando(String idempotencyKey, String idModelo, Integer versao, long versaoEsperada) {
    }
}
