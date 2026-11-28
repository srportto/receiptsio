package br.com.srportto.gestaocomprovantescommand.domain.port.in;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;

/**
 * POST /templates-estruturais e POST /templates-variaveis (idempotentes): mesmo corpo, rotas e tabelas diferentes.
 * Há um bean por tipo de template.
 */
public interface CriarTemplateUseCase {

    RespostaCriacao criar(Comando comando);

    record Comando(String idempotencyKey, String nome, String descricao) {
    }
}
