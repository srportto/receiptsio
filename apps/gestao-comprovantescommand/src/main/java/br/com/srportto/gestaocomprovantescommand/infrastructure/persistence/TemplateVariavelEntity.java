package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.UuidGenerator;

/** Linha de {@code catalogo.template_variavel} com as associações (sem indexador). */
@Entity
@Table(schema = "catalogo", name = "template_variavel")
class TemplateVariavelEntity {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    @Column(name = "id_template_variavel", updatable = false)
    UUID id;

    @Column(name = "nome_template")
    String nome;

    @Column(name = "descricao")
    String descricao;

    @Column(name = "situacao", updatable = false)
    String situacao;

    @Version
    @Column(name = "data_version")
    Long dataVersion;

    @Generated
    @Column(name = "data_hora_criacao", insertable = false, updatable = false)
    OffsetDateTime dataHoraCriacao;

    @Column(name = "data_hora_atualizacao")
    OffsetDateTime dataHoraAtualizacao;

    @OneToMany(mappedBy = "template", cascade = CascadeType.ALL, orphanRemoval = true)
    List<Campo> campos = new ArrayList<>();

    /** Linha de {@code catalogo.template_variavel_campo}. */
    @Entity(name = "TemplateVariavelCampoEntity")
    @Table(schema = "catalogo", name = "template_variavel_campo")
    static class Campo {

        @EmbeddedId
        AssociacaoId id;

        @MapsId("idTemplate")
        @ManyToOne(fetch = FetchType.LAZY)
        @JoinColumn(name = "id_template_variavel")
        TemplateVariavelEntity template;

        @Column(name = "ordem")
        Short ordem;

        @Column(name = "aceita_nulo_vazio")
        boolean aceitaNuloVazio;

        @Column(name = "descricao_campo_template")
        String descricaoCampoTemplate;

        @Generated
        @Column(name = "data_hora_criacao", insertable = false, updatable = false)
        OffsetDateTime dataHoraCriacao;

        @Column(name = "data_hora_atualizacao")
        OffsetDateTime dataHoraAtualizacao;
    }
}
