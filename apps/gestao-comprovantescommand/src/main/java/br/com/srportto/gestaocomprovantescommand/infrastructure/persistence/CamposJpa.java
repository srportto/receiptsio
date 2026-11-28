package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import br.com.srportto.gestaocomprovantescommand.domain.model.campo.Campo;
import br.com.srportto.gestaocomprovantescommand.domain.model.campo.NovoCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Nome;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.TipoDado;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Campos;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Adaptador JPA da porta {@link Campos}. Roda dentro da transação aberta pela porta {@code Transacao}. */
@Component
class CamposJpa implements Campos {

    @PersistenceContext
    private EntityManager entityManager;

    private final Clock relogio;

    CamposJpa(Clock relogio) {
        this.relogio = relogio;
    }

    @Override
    public Campo criar(NovoCampo novo) {
        var entidade = new CampoEntity();
        entidade.nomeCampo = novo.nomeCampo().valor();
        entidade.tipoDado = novo.tipoDado().name();
        entidade.descricaoBase = novo.descricaoBase() == null ? null : novo.descricaoBase().valor();
        entidade.dataHoraAtualizacao = OffsetDateTime.now(relogio);
        entityManager.persist(entidade);
        // IDENTITY já insere no persist; o flush garante a releitura da data de criação gerada pelo banco
        entityManager.flush();
        return paraDominio(entidade);
    }

    @Override
    public Optional<Campo> buscar(IdCampo idCampo) {
        return Optional.ofNullable(entityManager.find(CampoEntity.class, idCampo.valor())).map(CamposJpa::paraDominio);
    }

    @Override
    public Map<IdCampo, Campo> buscarPorIds(Set<IdCampo> ids) {
        if (ids.isEmpty()) {
            // "IN ()" é SQL inválido; lista vazia não precisa de consulta
            return Map.of();
        }
        return entityManager.createQuery("select c from CampoEntity c where c.idCampo in :ids", CampoEntity.class)
                .setParameter("ids", ids.stream().map(IdCampo::valor).toList())
                .getResultStream()
                .map(CamposJpa::paraDominio)
                .collect(Collectors.toUnmodifiableMap(Campo::idCampo, campo -> campo));
    }

    @Override
    public boolean existeComNomeETipo(Nome nomeCampo, TipoDado tipoDado) {
        // mesma expressão do índice único uk_campo_nome_tipo (LOWER(nome_campo), tipo_dado)
        return entityManager.createQuery("select count(c) from CampoEntity c "
                        + "where lower(c.nomeCampo) = lower(:nome) and c.tipoDado = :tipo", Long.class)
                .setParameter("nome", nomeCampo.valor())
                .setParameter("tipo", tipoDado.name())
                .getSingleResult() > 0;
    }

    private static Campo paraDominio(CampoEntity entidade) {
        return new Campo(new IdCampo(entidade.idCampo), new Nome(entidade.nomeCampo),
                TipoDado.valueOf(entidade.tipoDado),
                entidade.descricaoBase == null ? null : new Descricao(entidade.descricaoBase),
                entidade.dataHoraCriacao, entidade.dataHoraAtualizacao);
    }
}
