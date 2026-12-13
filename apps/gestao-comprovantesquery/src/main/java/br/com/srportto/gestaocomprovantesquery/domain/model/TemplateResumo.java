package br.com.srportto.gestaocomprovantesquery.domain.model;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Linha da listagem de templates (dos dois tipos), com a quantidade de campos associados. */
public record TemplateResumo(UUID idTemplate, String nome, String descricao, SituacaoTemplate situacao,
        int quantidadeCampos, OffsetDateTime dataHoraAtualizacao) {
}
