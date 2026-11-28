package br.com.srportto.gestaocomprovantescommand.domain.model.modelo;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ModeloPublicadoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.VersaoDesatualizadaException;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoModelo;
import java.time.OffsetDateTime;
import java.util.Objects;

/**
 * Agregado Modelo. Referencia os templates só por id (nulo = parte ainda não definida): alterar o modelo não carrega
 * nem trava template. {@code versaoControle} é o {@code data_version} (base do ETag e do If-Match).
 */
public record Modelo(ChaveModelo chave, Descricao descricao, SituacaoModelo situacao,
        IdTemplate idTemplateEstrutural, IdTemplate idTemplateVariavel, long versaoControle,
        OffsetDateTime dataHoraCriacao, OffsetDateTime dataHoraAtualizacao) {

    public Modelo {
        Objects.requireNonNull(chave, "chave");
        Objects.requireNonNull(descricao, "descricao");
        Objects.requireNonNull(situacao, "situacao");
    }

    /** If-Match: a alteração só vale sobre a versão que o cliente leu. */
    public void conferirVersao(long versaoEsperada) {
        if (versaoEsperada != versaoControle) {
            throw new VersaoDesatualizadaException(versaoEsperada, versaoControle);
        }
    }

    /** Aplica o merge patch; só em RASCUNHO. Template presente e nulo desvincula a parte. */
    public Modelo alterar(AlteracaoModelo alteracao, OffsetDateTime agora) {
        if (!situacao.editavel()) {
            throw new ModeloPublicadoException(chave.toString(), situacao.name());
        }
        return new Modelo(chave, alteracao.descricao().aplicar(descricao), situacao,
                alteracao.idTemplateEstrutural().aplicar(idTemplateEstrutural),
                alteracao.idTemplateVariavel().aplicar(idTemplateVariavel),
                versaoControle, dataHoraCriacao, agora);
    }
}
