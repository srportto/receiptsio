package br.com.srportto.gestaocomprovantesquery.domain.model;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Linha da listagem de templates (dos dois tipos).
 *
 * @param quantidadeCampos            campos associados ao template
 * @param quantidadeModelosQueUsam    modelos de qualquer situação que referenciam o template (do tipo listado)
 * @param possuiIndexador1            se há campo na posição de indexador 1; {@code null} nos templates variáveis
 */
public record TemplateResumo(UUID idTemplate, String nome, String descricao, SituacaoTemplate situacao,
        int quantidadeCampos, int quantidadeModelosQueUsam, Boolean possuiIndexador1,
        OffsetDateTime dataHoraAtualizacao) {
}
