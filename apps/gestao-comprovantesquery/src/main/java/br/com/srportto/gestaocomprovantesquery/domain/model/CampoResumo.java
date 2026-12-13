package br.com.srportto.gestaocomprovantesquery.domain.model;

import java.time.OffsetDateTime;

/** Linha da listagem de campos; {@code descricaoBase} é nula quando o campo não tem descrição. */
public record CampoResumo(long idCampo, String nomeCampo, TipoDado tipoDado, String descricaoBase,
        OffsetDateTime dataHoraAtualizacao) {
}
