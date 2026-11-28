package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.OffsetDateTime;
import org.hibernate.annotations.Generated;

/** Linha de {@code catalogo.campo}. Só a infraestrutura conhece; o domínio recebe {@code Campo}. */
@Entity
@Table(schema = "catalogo", name = "campo")
class CampoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_campo")
    Long idCampo;

    @Column(name = "nome_campo")
    String nomeCampo;

    @Column(name = "tipo_dado")
    String tipoDado;

    @Column(name = "descricao_base")
    String descricaoBase;

    @Version
    @Column(name = "data_version")
    Long dataVersion;

    // preenchida pelo DEFAULT do banco e relida após o INSERT; a role não tem UPDATE nesta coluna
    @Generated
    @Column(name = "data_hora_criacao", insertable = false, updatable = false)
    OffsetDateTime dataHoraCriacao;

    @Column(name = "data_hora_atualizacao")
    OffsetDateTime dataHoraAtualizacao;
}
