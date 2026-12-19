package br.com.srportto.gestaocomprovantescommand.domain.model.modelo;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ModeloPublicadoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.PrecondicaoNaoAtendidaException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.VersaoDesatualizadaException;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.ErroValidacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.PosicaoIndexador;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoModelo;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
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

    /** Situação antes da versão (design D3, passo 1): publicado responde 409 mesmo com If-Match velho. */
    public void exigirRascunho() {
        if (!situacao.editavel()) {
            throw new ModeloPublicadoException(chave.toString(), situacao.name());
        }
    }

    /**
     * Publica o rascunho (ATIVO). Antes de qualquer mudança, verifica todas as pré-condições e reporta as violações
     * juntas (422 em {@code errors[]}): estrutural ausente ({@code idTemplateEstrutural}), variável ausente
     * ({@code idTemplateVariavel}) e estrutural sem campo na posição de indexador 1
     * ({@code templateEstrutural.posicaoIndexador}) e nomes de campo ambíguos ({@code templates.nomeCampo}, com os
     * nomes na mensagem). Só RASCUNHO publica; o resto responde 409.
     *
     * <p>{@code estrutural} e {@code variavel} são os templates já travados pela aplicação; {@code null} = ausente.
     * {@code nomesAmbiguos} é calculado pela aplicação com {@code NomesAmbiguos.de}; lista vazia = sem ambiguidade.
     * A {@code versaoControle} não muda aqui: quem incrementa o {@code data_version} é o adaptador.
     */
    public Modelo publicar(TemplateEstrutural estrutural, TemplateVariavel variavel, List<String> nomesAmbiguos,
            OffsetDateTime agora) {
        if (!situacao.editavel()) {
            throw new ModeloPublicadoException(chave.toString(), situacao.name());
        }
        List<ErroValidacao> erros = new ArrayList<>();
        boolean estruturalPresente = idTemplateEstrutural != null && estrutural != null;
        if (!estruturalPresente) {
            erros.add(new ErroValidacao("idTemplateEstrutural", "template estrutural ausente"));
        }
        if (idTemplateVariavel == null || variavel == null) {
            erros.add(new ErroValidacao("idTemplateVariavel", "template variável ausente"));
        }
        // o indexador só se checa com o estrutural presente: ausência já foi reportada acima
        if (estruturalPresente && estrutural.campos().stream().noneMatch(Modelo::indexadorUm)) {
            erros.add(new ErroValidacao("templateEstrutural.posicaoIndexador",
                    "template estrutural sem campo na posição de indexador 1"));
        }
        // dois campos diferentes com o mesmo nome na união dos templates: a composição do modelo não seria única
        if (!nomesAmbiguos.isEmpty()) {
            erros.add(new ErroValidacao("templates.nomeCampo",
                    "campos diferentes com o mesmo nome: " + String.join(", ", nomesAmbiguos)));
        }
        if (!erros.isEmpty()) {
            throw new PrecondicaoNaoAtendidaException(erros);
        }
        return new Modelo(chave, descricao, SituacaoModelo.ATIVO, idTemplateEstrutural, idTemplateVariavel,
                versaoControle, dataHoraCriacao, agora);
    }

    private static boolean indexadorUm(AssociacaoEstrutural associacao) {
        return associacao.posicaoIndexador() != null
                && associacao.posicaoIndexador().valor() == PosicaoIndexador.MINIMA;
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
