package br.com.srportto.gestaocomprovantescommand.domain.port.in;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;

/** POST /modelos (idempotente): cria sempre em RASCUNHO. */
public interface CriarModeloUseCase {

    RespostaCriacao criar(Comando comando);

    record Comando(String idempotencyKey, String idModelo, Integer versao, String descricao,
            String idTemplateEstrutural, String idTemplateVariavel) {
    }
}
