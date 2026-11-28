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

    @Override
    public Modelo criar(NovoModelo novo) {
        var entidade = new ModeloEntity();
        entidade.chave = chaveEntidade(novo.chave());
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
