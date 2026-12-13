package br.com.srportto.gestaocomprovantescommand.domain.port.in;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;

/**
 * POST /modelos/{idModelo}/versoes/{versao}/clones (idempotente, chave escopada pela rota com o path): cria em
 * RASCUNHO a próxima versão do idModelo a partir da origem, com templates copiados. A origem não muda.
 */
public interface ClonarModeloUseCase {

    RespostaCriacao clonar(Comando comando);

    /** {@code versao} e {@code idModelo} vêm do path já lidos; {@code descricao} é a do corpo, opcional. */
    record Comando(String idempotencyKey, String idModelo, Integer versao, String descricao) {
    }
}
