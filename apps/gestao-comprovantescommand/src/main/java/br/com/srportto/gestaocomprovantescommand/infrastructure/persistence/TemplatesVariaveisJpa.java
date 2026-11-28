package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import br.com.srportto.gestaocomprovantescommand.domain.exception.VersaoDesatualizadaException;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.NovoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.SubstituicaoCampos;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Nome;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Ordem;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesVariaveis;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Adaptador JPA da porta {@link TemplatesVariaveis}; mesma mecânica do estrutural, sem indexador. */
@Component
class TemplatesVariaveisJpa implements TemplatesVariaveis {

    @PersistenceContext
    private EntityManager entityManager;

    private final Clock relogio;

    TemplatesVariaveisJpa(Clock relogio) {
        this.relogio = relogio;
    }

    @Override
    public boolean existe(IdTemplate idTemplate) {
        return entityManager.find(TemplateVariavelEntity.class, idTemplate.valor()) != null;
    }

    @Override
    public Optional<TemplateVariavel> buscar(IdTemplate idTemplate) {
        return entityManager.createQuery("select t from TemplateVariavelEntity t left join fetch t.campos "
                        + "where t.id = :id", TemplateVariavelEntity.class)
                .setParameter("id", idTemplate.valor())
                .getResultStream()
                .findFirst()
                .map(TemplatesVariaveisJpa::paraDominio);
    }

    @Override
    public TemplateVariavel criar(NovoTemplate novo) {
        var entidade = new TemplateVariavelEntity();
        entidade.nome = novo.nome().valor();
        entidade.descricao = novo.descricao() == null ? null : novo.descricao().valor();
        entidade.situacao = SituacaoTemplate.RASCUNHO.name();
        entidade.dataHoraAtualizacao = OffsetDateTime.now(relogio);
        entityManager.persist(entidade);
        entityManager.flush();
        return paraDominio(entidade);
    }

    @Override
    public TemplateVariavel substituirCampos(SubstituicaoCampos<TemplateVariavel, AssociacaoVariavel> substituicao) {
        TemplateVariavel template = substituicao.template();
        TemplateVariavelEntity entidade = entityManager.find(TemplateVariavelEntity.class,
                template.idTemplate().valor());
        // mesma mecânica de TemplatesEstruturaisJpa.carregar: a comparação só pega domínio de fora desta transação;
        // o lock com a versão na condição trava e confere no banco ANTES de mexer na coleção (stale → 412)
        if (entidade.dataVersion != template.versaoControle()) {
            throw new VersaoDesatualizadaException(template.versaoControle(), entidade.dataVersion);
        }
        entityManager.lock(entidade, LockModeType.PESSIMISTIC_WRITE);
        OffsetDateTime agora = template.dataHoraAtualizacao();
        var diferenca = substituicao.diferenca();

        Set<Long> retirados = diferenca.remover().stream().map(IdCampo::valor).collect(Collectors.toSet());
        entidade.campos.removeIf(linha -> retirados.contains(linha.id.idCampo));
        for (AssociacaoVariavel associacao : diferenca.alterar()) {
            entidade.campos.stream().filter(linha -> linha.id.idCampo == associacao.idCampo().valor()).findFirst()
                    .ifPresent(linha -> copiar(associacao, linha, agora));
        }
        for (AssociacaoVariavel associacao : diferenca.incluir()) {
            var linha = new TemplateVariavelEntity.Campo();
            linha.id = new AssociacaoId(entidade.id, associacao.idCampo().valor());
            linha.template = entidade;
            copiar(associacao, linha, agora);
            entidade.campos.add(linha);
        }
        subirVersao(entidade, agora);
        entityManager.flush();
        return paraDominio(entidade);
    }

    /**
     * A versão do template sobe exatamente uma vez por substituição, mesmo quando só as associações mudam (elas são
     * o lado inverso e não sujam a raiz). Renovar a data de atualização suja a raiz e o flush sobe a versão já
     * aqui, o que permite devolver o ETag certo. Com a data igual (raiz limpa), o incremento é forçado na hora com
     * PESSIMISTIC_FORCE_INCREMENT (trava a linha, limitado pelo lock_timeout). OPTIMISTIC_FORCE_INCREMENT foi medido
     * e descartado: com a raiz suja incrementa de novo no commit (+2); com a raiz limpa só incrementa no commit, e o
     * ETag devolvido ficaria uma versão atrás.
     */
    private void subirVersao(TemplateVariavelEntity entidade, OffsetDateTime agora) {
        if (entidade.dataHoraAtualizacao != null && entidade.dataHoraAtualizacao.isEqual(agora)) {
            entityManager.lock(entidade, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        } else {
            entidade.dataHoraAtualizacao = agora;
        }
    }

    private static void copiar(AssociacaoVariavel origem, TemplateVariavelEntity.Campo destino,
            OffsetDateTime agora) {
        destino.ordem = (short) origem.ordem().valor();
        destino.aceitaNuloVazio = origem.aceitaNuloVazio();
        destino.descricaoCampoTemplate = origem.descricaoCampoTemplate() == null ? null
                : origem.descricaoCampoTemplate().valor();
        destino.dataHoraAtualizacao = agora;
    }

    private static TemplateVariavel paraDominio(TemplateVariavelEntity entidade) {
        var campos = entidade.campos.stream().map(linha -> new AssociacaoVariavel(new IdCampo(linha.id.idCampo),
                new Ordem(linha.ordem), linha.aceitaNuloVazio,
                linha.descricaoCampoTemplate == null ? null : new Descricao(linha.descricaoCampoTemplate))).toList();
        return new TemplateVariavel(new IdTemplate(entidade.id), new Nome(entidade.nome),
                entidade.descricao == null ? null : new Descricao(entidade.descricao),
                SituacaoTemplate.valueOf(entidade.situacao), entidade.dataVersion, entidade.dataHoraCriacao,
                entidade.dataHoraAtualizacao, campos);
    }
}
