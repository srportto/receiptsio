package br.com.srportto.gestaocomprovantescommand.domain.model.campo;

import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Nome;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.TipoDado;
import java.time.OffsetDateTime;

/** Campo do catálogo, reutilizável em vários templates. {@code descricaoBase} é opcional (nula). */
public record Campo(IdCampo idCampo, Nome nomeCampo, TipoDado tipoDado, Descricao descricaoBase,
        OffsetDateTime dataHoraCriacao, OffsetDateTime dataHoraAtualizacao) {
}
