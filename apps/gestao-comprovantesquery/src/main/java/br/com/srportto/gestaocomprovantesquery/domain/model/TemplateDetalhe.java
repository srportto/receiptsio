package br.com.srportto.gestaocomprovantesquery.domain.model;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Template com os campos em ordem e os modelos que o referenciam. {@code C} é {@link CampoEstrutural} ou
 * {@link CampoVariavel}. Sem versão técnica: a visão editável (com ETag) fica na aplicação de escrita.
 *
 * <p>{@code modelosQueUsam} não é paginada e tem teto de {@value #LIMITE_MODELOS_QUE_USAM} itens (design D5).
 */
public record TemplateDetalhe<C>(UUID idTemplate, String nome, String descricao, SituacaoTemplate situacao,
        OffsetDateTime dataHoraCriacao, OffsetDateTime dataHoraAtualizacao, List<C> campos,
        List<ModeloReferencia> modelosQueUsam, boolean modelosQueUsamTruncado) {

    public static final int LIMITE_MODELOS_QUE_USAM = 200;

    public TemplateDetalhe {
        campos = List.copyOf(campos);
        modelosQueUsam = List.copyOf(modelosQueUsam);
    }

    /**
     * Monta o detalhe a partir dos modelos lidos com {@code LIMIT LIMITE + 1}: se veio um a mais que o teto, corta no
     * teto e marca o truncamento, sem precisar de um {@code count(*)} separado.
     */
    public static <C> TemplateDetalhe<C> de(UUID idTemplate, String nome, String descricao, SituacaoTemplate situacao,
            OffsetDateTime dataHoraCriacao, OffsetDateTime dataHoraAtualizacao, List<C> campos,
            List<ModeloReferencia> modelosLidos) {
        boolean truncado = modelosLidos.size() > LIMITE_MODELOS_QUE_USAM;
        var modelos = truncado ? modelosLidos.subList(0, LIMITE_MODELOS_QUE_USAM) : modelosLidos;
        return new TemplateDetalhe<>(idTemplate, nome, descricao, situacao, dataHoraCriacao, dataHoraAtualizacao,
                campos, modelos, truncado);
    }
}
