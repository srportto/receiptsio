package br.com.srportto.gestaocomprovantescommand.domain.port.in;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;

/**
 * POST /templates-estruturais e POST /templates-variaveis (idempotentes): mesmo corpo, rotas e tabelas diferentes.
 * Há um bean por tipo de template. Com {@code idTemplateOrigem}, o novo template recebe as associações da origem.
 */
public interface CriarTemplateUseCase {

    RespostaCriacao criar(Comando comando);

    /** {@code idTemplateOrigem} é o id bruto do corpo, opcional ({@code null} = template vazio). */
    record Comando(String idempotencyKey, String nome, String descricao, String idTemplateOrigem) {

        /** Criação sem origem. */
        public Comando(String idempotencyKey, String nome, String descricao) {
            this(idempotencyKey, nome, descricao, null);
        }
    }
}
