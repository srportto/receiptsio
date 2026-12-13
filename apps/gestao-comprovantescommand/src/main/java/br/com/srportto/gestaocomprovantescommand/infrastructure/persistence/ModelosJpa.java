package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import br.com.srportto.gestaocomprovantescommand.domain.exception.VersaoDesatualizadaException;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.Modelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.NovoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Versao;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Modelos;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Adaptador JPA da porta {@link Modelos}. */
@Component
class ModelosJpa implements Modelos {

    @PersistenceContext
    private EntityManager entityManager;

    private final Clock relogio;

    ModelosJpa(Clock relogio) {
        this.relogio = relogio;
    }

    @Override
    public boolean existe(ChaveModelo chave) {
        return entityManager.find(ModeloEntity.class, chaveEntidade(chave)) != null;
    }

    @Override
    public Optional<Modelo> buscar(ChaveModelo chave) {
        return Optional.ofNullable(entityManager.find(ModeloEntity.class, chaveEntidade(chave)))
                .map(ModelosJpa::paraDominio);
    }

    /**
     * Lock e leitura na mesma transação (ver {@link Modelos#travarEObterMaiorVersao}): o {@code pg_advisory_xact_lock}
     * espera até o commit/rollback de quem o tem, e o {@code max} só roda depois de obtido. Espera acima do
     * lock_timeout da sessão sai como SQLSTATE 55P03 e vira 503.
     */
    @Override
    public Optional<Versao> travarEObterMaiorVersao(IdModelo idModelo) {
        entityManager.createNativeQuery(
                "SELECT pg_advisory_xact_lock(hashtextextended('catalogo.modelo:' || :idModelo, 0))")
                .setParameter("idModelo", idModelo.valor())
                .getSingleResult();
        Object maior = entityManager.createNativeQuery(
                "SELECT max(versao) FROM catalogo.modelo WHERE id_modelo = :idModelo")
                .setParameter("idModelo", idModelo.valor())
                .getSingleResult();
        return maior == null ? Optional.empty() : Optional.of(new Versao(((Number) maior).intValue()));
    }

    @Override
    public Modelo criar(ChaveModelo chave, NovoModelo novo) {
        var entidade = new ModeloEntity();
        entidade.chave = chaveEntidade(chave);
        entidade.descricao = novo.descricao().valor();
        entidade.situacao = novo.situacao().name();
        entidade.idTemplateEstrutural = uuid(novo.idTemplateEstrutural());
        entidade.idTemplateVariavel = uuid(novo.idTemplateVariavel());
        entidade.dataHoraAtualizacao = OffsetDateTime.now(relogio);
        entityManager.persist(entidade);
        entityManager.flush();
        return paraDominio(entidade);
    }

    @Override
    public Modelo alterar(Modelo alterado) {
        ModeloEntity entidade = entityManager.find(ModeloEntity.class, chaveEntidade(alterado.chave()));
        if (!entidade.dataVersion.equals(alterado.versaoControle())) {
            throw new VersaoDesatualizadaException(alterado.versaoControle(), entidade.dataVersion);
        }
        entidade.descricao = alterado.descricao().valor();
        entidade.idTemplateEstrutural = uuid(alterado.idTemplateEstrutural());
        entidade.idTemplateVariavel = uuid(alterado.idTemplateVariavel());
        entidade.dataHoraAtualizacao = alterado.dataHoraAtualizacao();
        // o flush aplica o UPDATE ... WHERE data_version = ? e sobe a versão devolvida
        entityManager.flush();
        return paraDominio(entidade);
    }

    /** {@code SELECT ... FOR UPDATE} do modelo (publicação, D3 passo 1); a espera é limitada pelo lock_timeout. */
    @Override
    public Optional<Modelo> travarEBuscar(ChaveModelo chave) {
        return Optional.ofNullable(entityManager.find(ModeloEntity.class, chaveEntidade(chave),
                LockModeType.PESSIMISTIC_WRITE)).map(ModelosJpa::paraDominio);
    }

    /**
     * Situação é {@code updatable = false} no mapeamento (só a publicação a muda), então o {@code UPDATE} é nativo:
     * condicionado à versão conferida e com {@code data_version + 1}. A entidade gerenciada é recarregada depois, para
     * a versão nova voltar no retorno. Zero linhas significa que a versão mudou desde a leitura: 412.
     */
    @Override
    public Modelo publicar(Modelo publicado) {
        ModeloEntity.Chave chave = chaveEntidade(publicado.chave());
        int atualizadas = entityManager.createNativeQuery("""
                UPDATE catalogo.modelo
                   SET situacao = 'ATIVO', data_version = data_version + 1, data_hora_atualizacao = :agora
                 WHERE id_modelo = :idModelo AND versao = :versao AND data_version = :versaoEsperada
                """)
                .setParameter("agora", publicado.dataHoraAtualizacao())
                .setParameter("idModelo", chave.idModelo)
                .setParameter("versao", (int) chave.versao)
                .setParameter("versaoEsperada", publicado.versaoControle())
                .executeUpdate();
        ModeloEntity entidade = entityManager.find(ModeloEntity.class, chave);
        if (atualizadas == 0) {
            throw new VersaoDesatualizadaException(publicado.versaoControle(), entidade.dataVersion);
        }
        entityManager.refresh(entidade);
        return paraDominio(entidade);
    }

    private static ModeloEntity.Chave chaveEntidade(ChaveModelo chave) {
        return new ModeloEntity.Chave(chave.idModelo().valor(), (short) chave.versao().valor());
    }

    private static UUID uuid(IdTemplate id) {
        return id == null ? null : id.valor();
    }

    private static IdTemplate idTemplate(UUID uuid) {
        return uuid == null ? null : new IdTemplate(uuid);
    }

    private static Modelo paraDominio(ModeloEntity entidade) {
        var chave = new ChaveModelo(new IdModelo(entidade.chave.idModelo), new Versao(entidade.chave.versao));
        return new Modelo(chave, new Descricao(entidade.descricao), SituacaoModelo.valueOf(entidade.situacao),
                idTemplate(entidade.idTemplateEstrutural), idTemplate(entidade.idTemplateVariavel),
                entidade.dataVersion, entidade.dataHoraCriacao, entidade.dataHoraAtualizacao);
    }
}
