package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import br.com.srportto.gestaocomprovantescommand.domain.exception.VersaoDesatualizadaException;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.NovoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.SubstituicaoCampos;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Nome;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Ordem;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.PosicaoIndexador;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesEstruturais;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Adaptador JPA da porta {@link TemplatesEstruturais}. A substituição da lista aplica a diferença calculada pelo
 * domínio sobre a coleção ({@code orphanRemoval} apaga os retirados) e força o incremento da versão do template
 * (design D2/D5); unicidades de ordem e indexador são deferidas e só valem no commit.
 */
@Component
class TemplatesEstruturaisJpa implements TemplatesEstruturais {

    @PersistenceContext
    private EntityManager entityManager;

    private final Clock relogio;

    TemplatesEstruturaisJpa(Clock relogio) {
        this.relogio = relogio;
    }

    @Override
    public boolean existe(IdTemplate idTemplate) {
        return entityManager.find(TemplateEstruturalEntity.class, idTemplate.valor()) != null;
    }

    @Override
    public Optional<TemplateEstrutural> buscar(IdTemplate idTemplate) {
        return entityManager.createQuery("select t from TemplateEstruturalEntity t left join fetch t.campos "
                        + "where t.id = :id", TemplateEstruturalEntity.class)
                .setParameter("id", idTemplate.valor())
                .getResultStream()
                .findFirst()
                .map(TemplatesEstruturaisJpa::paraDominio);
    }

    @Override
    public TemplateEstrutural criar(NovoTemplate novo) {
        var entidade = new TemplateEstruturalEntity();
        entidade.nome = novo.nome().valor();
        entidade.descricao = novo.descricao() == null ? null : novo.descricao().valor();
        entidade.situacao = SituacaoTemplate.RASCUNHO.name();
        entidade.dataHoraAtualizacao = OffsetDateTime.now(relogio);
        entityManager.persist(entidade);
        entityManager.flush();
        return paraDominio(entidade);
    }

    @Override
    public TemplateEstrutural alterar(TemplateEstrutural alterado) {
        TemplateEstruturalEntity entidade = carregar(alterado.idTemplate(), alterado.versaoControle());
        entidade.nome = alterado.nome().valor();
        entidade.descricao = alterado.descricao() == null ? null : alterado.descricao().valor();
        entidade.dataHoraAtualizacao = alterado.dataHoraAtualizacao();
        entityManager.flush();
        return paraDominio(entidade);
    }

    @Override
    public TemplateEstrutural substituirCampos(
            SubstituicaoCampos<TemplateEstrutural, AssociacaoEstrutural> substituicao) {
        TemplateEstrutural template = substituicao.template();
        TemplateEstruturalEntity entidade = carregar(template.idTemplate(), template.versaoControle());
        OffsetDateTime agora = template.dataHoraAtualizacao();
        var diferenca = substituicao.diferenca();

        Set<Long> retirados = diferenca.remover().stream().map(IdCampo::valor).collect(Collectors.toSet());
        entidade.campos.removeIf(linha -> retirados.contains(linha.id.idCampo));
        for (AssociacaoEstrutural associacao : diferenca.alterar()) {
            entidade.campos.stream().filter(linha -> linha.id.idCampo == associacao.idCampo().valor()).findFirst()
                    .ifPresent(linha -> copiar(associacao, linha, agora));
        }
        for (AssociacaoEstrutural associacao : diferenca.incluir()) {
            var linha = new TemplateEstruturalEntity.Campo();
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
     * Entidade gerenciada, travada e conferida no banco ANTES de qualquer mudança na coleção (achado I1 da auditoria):
     * o {@code PESSIMISTIC_WRITE} faz {@code SELECT ... FOR UPDATE} com {@code data_version} na condição; se outra
     * transação confirmou depois da leitura, não há linha e o Hibernate lança StaleObjectStateException (412). Sem
     * isso, o flush gravaria as associações antes do UPDATE versionado da raiz, e uma corrida incluindo o mesmo campo
     * bateria na PK (23505, não deferida) e viraria 409. A espera pelo lock é limitada pelo lock_timeout (2 s, 503).
     *
     * <p>A comparação abaixo só pega domínio carregado FORA desta transação (o mesmo contexto devolve a mesma
     * versão); a garantia contra a corrida é o lock conferido no banco.
     */
    private TemplateEstruturalEntity carregar(IdTemplate id, long versaoCarregada) {
        TemplateEstruturalEntity entidade = entityManager.find(TemplateEstruturalEntity.class, id.valor());
        if (entidade.dataVersion != versaoCarregada) {
            throw new VersaoDesatualizadaException(versaoCarregada, entidade.dataVersion);
        }
        entityManager.lock(entidade, LockModeType.PESSIMISTIC_WRITE);
        return entidade;
    }

    /**
     * A versão do template sobe exatamente uma vez por substituição, mesmo quando só as associações mudam (elas são
     * o lado inverso e não sujam a raiz). Renovar a data de atualização suja a raiz e o flush sobe a versão já
     * aqui, o que permite devolver o ETag certo. Com a data igual (raiz limpa), o incremento é forçado na hora com
     * PESSIMISTIC_FORCE_INCREMENT (trava a linha, limitado pelo lock_timeout). OPTIMISTIC_FORCE_INCREMENT foi medido
     * e descartado: com a raiz suja incrementa de novo no commit (+2); com a raiz limpa só incrementa no commit, e o
     * ETag devolvido ficaria uma versão atrás.
     */
    private void subirVersao(TemplateEstruturalEntity entidade, OffsetDateTime agora) {
        if (entidade.dataHoraAtualizacao != null && entidade.dataHoraAtualizacao.isEqual(agora)) {
            entityManager.lock(entidade, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        } else {
            entidade.dataHoraAtualizacao = agora;
        }
    }

    /**
     * Cópia em lote (design D4): um único {@code INSERT ... SELECT} a partir das associações da origem. Não usa o
     * mapeamento JPA das linhas: o destino acabou de ser criado em RASCUNHO, sem modelo referenciando, e o trigger
     * de imutabilidade só confere e deixa passar. A origem não é travada nem alterada.
     */
    @Override
    public void copiarAssociacoes(IdTemplate origem, IdTemplate destino) {
        entityManager.flush();
        entityManager.createNativeQuery("""
                INSERT INTO catalogo.template_estrutural_campo (id_template_estrutural, id_campo, ordem,
                    posicao_indexador, aceita_nulo_vazio, descricao_campo_template, data_hora_atualizacao)
                SELECT CAST(:destino AS uuid), id_campo, ordem, posicao_indexador, aceita_nulo_vazio,
                       descricao_campo_template, CAST(:agora AS timestamptz)
                  FROM catalogo.template_estrutural_campo
                 WHERE id_template_estrutural = CAST(:origem AS uuid)
                """)
                .setParameter("destino", destino.valor())
                .setParameter("origem", origem.valor())
                .setParameter("agora", OffsetDateTime.now(relogio))
                .executeUpdate();
        // o destino já está gerenciado (criado com persist nesta transação) e com a coleção vazia em memória; a cópia é
        // nativa e não a atualiza, então a releitura só vê as associações depois de um refresh (design D3)
        TemplateEstruturalEntity destinoGerenciado = entityManager.find(TemplateEstruturalEntity.class, destino.valor());
        if (destinoGerenciado != null) {
            entityManager.refresh(destinoGerenciado);
        }
    }

    /** Trava a raiz ({@code FOR UPDATE}) antes de ler as associações, na mesma transação (publicação, D3 passo 2). */
    @Override
    public Optional<TemplateEstrutural> travarEBuscar(IdTemplate idTemplate) {
        if (entityManager.find(TemplateEstruturalEntity.class, idTemplate.valor(), LockModeType.PESSIMISTIC_WRITE)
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
                UPDATE catalogo.template_estrutural
                   SET situacao = 'PUBLICADO', data_version = data_version + 1, data_hora_atualizacao = :agora
                 WHERE id_template_estrutural = CAST(:id AS uuid) AND situacao = 'RASCUNHO'
                """)
                .setParameter("agora", agora)
                .setParameter("id", idTemplate.valor())
                .executeUpdate();
        TemplateEstruturalEntity entidade = entityManager.find(TemplateEstruturalEntity.class, idTemplate.valor());
        if (entidade != null) {
            entityManager.refresh(entidade);
        }
    }

    private static void copiar(AssociacaoEstrutural origem, TemplateEstruturalEntity.Campo destino,
            OffsetDateTime agora) {
        destino.ordem = (short) origem.ordem().valor();
        destino.posicaoIndexador = origem.posicaoIndexador() == null ? null
                : (short) origem.posicaoIndexador().valor();
        destino.aceitaNuloVazio = origem.aceitaNuloVazio();
        destino.descricaoCampoTemplate = origem.descricaoCampoTemplate() == null ? null
                : origem.descricaoCampoTemplate().valor();
        destino.dataHoraAtualizacao = agora;
    }

    private static TemplateEstrutural paraDominio(TemplateEstruturalEntity entidade) {
        var campos = entidade.campos.stream().map(linha -> new AssociacaoEstrutural(new IdCampo(linha.id.idCampo),
                new Ordem(linha.ordem), linha.aceitaNuloVazio,
                linha.posicaoIndexador == null ? null : new PosicaoIndexador(linha.posicaoIndexador),
                linha.descricaoCampoTemplate == null ? null : new Descricao(linha.descricaoCampoTemplate))).toList();
        return new TemplateEstrutural(new IdTemplate(entidade.id), new Nome(entidade.nome),
                entidade.descricao == null ? null : new Descricao(entidade.descricao),
                SituacaoTemplate.valueOf(entidade.situacao), entidade.dataVersion, entidade.dataHoraCriacao,
                entidade.dataHoraAtualizacao, campos);
    }
}
