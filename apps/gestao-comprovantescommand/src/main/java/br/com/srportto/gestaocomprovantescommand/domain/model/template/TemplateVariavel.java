package br.com.srportto.gestaocomprovantescommand.domain.model.template;

import br.com.srportto.gestaocomprovantescommand.domain.exception.TemplatePublicadoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.VersaoDesatualizadaException;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Nome;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoTemplate;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Agregado template variável: raiz das próprias associações (sem indexador), em ordem crescente. Só muda em
 * RASCUNHO: nome/descrição (PATCH, design D6) e a substituição da lista de campos.
 */
public record TemplateVariavel(IdTemplate idTemplate, Nome nome, Descricao descricao, SituacaoTemplate situacao,
        long versaoControle, OffsetDateTime dataHoraCriacao, OffsetDateTime dataHoraAtualizacao,
        List<AssociacaoVariavel> campos) implements Template {

    public TemplateVariavel {
        Objects.requireNonNull(idTemplate, "idTemplate");
        Objects.requireNonNull(nome, "nome");
        Objects.requireNonNull(situacao, "situacao");
        campos = campos.stream().sorted(Comparator.comparing(Associacao::ordem)).toList();
    }

    public void conferirVersao(long versaoEsperada) {
        if (versaoEsperada != versaoControle) {
            throw new VersaoDesatualizadaException(versaoEsperada, versaoControle);
        }
    }

    /** Renomeia/redescreve em RASCUNHO (merge patch já validado); publicado recusa com 409. */
    public TemplateVariavel alterar(AlteracaoTemplate alteracao, OffsetDateTime agora) {
        exigirRascunho();
        return new TemplateVariavel(idTemplate, alteracao.nome().aplicar(nome),
                alteracao.descricao().aplicar(descricao), situacao, versaoControle, dataHoraCriacao, agora, campos);
    }

    public SubstituicaoCampos<TemplateVariavel, AssociacaoVariavel> substituirCampos(
            List<AssociacaoVariavel> listaFinal, OffsetDateTime agora) {
        if (!situacao.editavel()) {
            throw new TemplatePublicadoException(idTemplate.toString());
        }
        var atualizado = new TemplateVariavel(idTemplate, nome, descricao, situacao, versaoControle,
                dataHoraCriacao, agora, listaFinal);
        return new SubstituicaoCampos<>(atualizado, Diferenca.calcular(campos, listaFinal));
    }

    private void exigirRascunho() {
        if (!situacao.editavel()) {
            throw new TemplatePublicadoException(idTemplate.toString());
        }
    }

    public Set<IdCampo> idsCampos() {
        return campos.stream().map(Associacao::idCampo).collect(Collectors.toUnmodifiableSet());
    }
}
