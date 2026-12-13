package br.com.srportto.gestaocomprovantescommand.domain.port.in;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;

/**
 * POST /modelos (idempotente): cria em RASCUNHO a versão 1 de um idModelo novo; idModelo existente é 409 (para outra
 * versão, clonar). A versão não é entrada.
 */
public interface CriarModeloUseCase {

    RespostaCriacao criar(Comando comando);

    record Comando(String idempotencyKey, String idModelo, String descricao, String idTemplateEstrutural,
            String idTemplateVariavel) {
    }
}
