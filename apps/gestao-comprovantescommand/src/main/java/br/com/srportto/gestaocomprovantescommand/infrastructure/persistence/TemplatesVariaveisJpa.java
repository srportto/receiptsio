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
    public TemplateVariavel alterar(TemplateVariavel alterado) {
        TemplateVariavelEntity entidade = carregar(alterado.idTemplate(), alterado.versaoControle());
        entidade.nome = alterado.nome().valor();
        entidade.descricao = alterado.descricao() == null ? null : alterado.descricao().valor();
        entidade.dataHoraAtualizacao = alterado.dataHoraAtualizacao();
        entityManager.flush();
        return paraDominio(entidade);
    }

    /** Mesma trava do estrutural: a versão na condição do lock confere no banco antes de alterar (stale → 412). */
    private TemplateVariavelEntity carregar(IdTemplate id, long versaoCarregada) {
        TemplateVariavelEntity entidade = entityManager.find(TemplateVariavelEntity.class, id.valor());
        if (entidade.dataVersion != versaoCarregada) {
            throw new VersaoDesatualizadaException(versaoCarregada, entidade.dataVersion);
        }
        entityManager.lock(entidade, LockModeType.PESSIMISTIC_WRITE);
        return entidade;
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

    /** Cópia em lote das associações variáveis (design D4): um único {@code INSERT ... SELECT}, sem travar a origem. */
    @Override
    public void copiarAssociacoes(IdTemplate origem, IdTemplate destino) {
        entityManager.flush();
        entityManager.createNativeQuery("""
                INSERT INTO catalogo.template_variavel_campo (id_template_variavel, id_campo, ordem,
                    aceita_nulo_vazio, descricao_campo_template, data_hora_atualizacao)
                SELECT CAST(:destino AS uuid), id_campo, ordem, aceita_nulo_vazio,
                       descricao_campo_template, CAST(:agora AS timestamptz)
                  FROM catalogo.template_variavel_campo
                 WHERE id_template_variavel = CAST(:origem AS uuid)
                """)
                .setParameter("destino", destino.valor())
                .setParameter("origem", origem.valor())
                .setParameter("agora", OffsetDateTime.now(relogio))
                .executeUpdate();
        // mesma razão do estrutural: o destino gerenciado tem a coleção vazia em memória, e a releitura precisa do refresh
        TemplateVariavelEntity destinoGerenciado = entityManager.find(TemplateVariavelEntity.class, destino.valor());
        if (destinoGerenciado != null) {
            entityManager.refresh(destinoGerenciado);
        }
    }

    /** Trava a raiz ({@code FOR UPDATE}) antes de ler as associações, na mesma transação (publicação, D3 passo 2). */
    @Override
    public Optional<TemplateVariavel> travarEBuscar(IdTemplate idTemplate) {
        if (entityManager.find(TemplateVariavelEntity.class, idTemplate.valor(), LockModeType.PESSIMISTIC_WRITE)
                == null) {
            return Optional.empty();
        }
        return buscar(idTemplate);
    }

    /**
     * Situação é {@code updatable = false} (só a publicação muda): {@code UPDATE} nativo só nas linhas RASCUNHO, com
     * {@code data_version + 1}. A entidade já gerenciada é recarregada para não devolver estado velho.
     */
    @Override
    public void marcarPublicado(IdTemplate idTemplate, OffsetDateTime agora) {
        entityManager.createNativeQuery("""
                UPDATE catalogo.template_variavel
                   SET situacao = 'PUBLICADO', data_version = data_version + 1, data_hora_atualizacao = :agora
                 WHERE id_template_variavel = CAST(:id AS uuid) AND situacao = 'RASCUNHO'
                """)
                .setParameter("agora", agora)
                .setParameter("id", idTemplate.valor())
                .executeUpdate();
        TemplateVariavelEntity entidade = entityManager.find(TemplateVariavelEntity.class, idTemplate.valor());
        if (entidade != null) {
            entityManager.refresh(entidade);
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
