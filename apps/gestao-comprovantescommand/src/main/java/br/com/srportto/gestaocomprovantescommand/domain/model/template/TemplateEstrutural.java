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
 * Agregado template estrutural: raiz que guarda as próprias associações, em ordem crescente. Só muda em RASCUNHO.
 * {@code versaoControle} é o {@code data_version}; substituir a lista também sobe a versão (feito pelo adaptador).
 */
public record TemplateEstrutural(IdTemplate idTemplate, Nome nome, Descricao descricao, SituacaoTemplate situacao,
        long versaoControle, OffsetDateTime dataHoraCriacao, OffsetDateTime dataHoraAtualizacao,
        List<AssociacaoEstrutural> campos) implements Template {

    public TemplateEstrutural {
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

    public TemplateEstrutural alterar(AlteracaoTemplate alteracao, OffsetDateTime agora) {
        exigirRascunho();
        return new TemplateEstrutural(idTemplate, alteracao.nome().aplicar(nome),
                alteracao.descricao().aplicar(descricao), situacao, versaoControle, dataHoraCriacao, agora, campos);
    }

    /** Troca a lista inteira pela lista final (já validada) e calcula a diferença a aplicar. */
    public SubstituicaoCampos<TemplateEstrutural, AssociacaoEstrutural> substituirCampos(
            List<AssociacaoEstrutural> listaFinal, OffsetDateTime agora) {
        exigirRascunho();
        var atualizado = new TemplateEstrutural(idTemplate, nome, descricao, situacao, versaoControle,
                dataHoraCriacao, agora, listaFinal);
        return new SubstituicaoCampos<>(atualizado, Diferenca.calcular(campos, listaFinal));
    }

    public Set<IdCampo> idsCampos() {
        return campos.stream().map(Associacao::idCampo).collect(Collectors.toUnmodifiableSet());
    }

    private void exigirRascunho() {
        if (!situacao.editavel()) {
            throw new TemplatePublicadoException(idTemplate.toString());
        }
    }
}
