package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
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

/** Linha de {@code catalogo.template_estrutural} com as associações (o template é a raiz, design D1). */
@Entity
@Table(schema = "catalogo", name = "template_estrutural")
class TemplateEstruturalEntity {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    @Column(name = "id_template_estrutural", updatable = false)
    UUID id;

    @Column(name = "nome_template")
    String nome;

    @Column(name = "descricao")
    String descricao;

    // a role não tem UPDATE (situacao): só a feature de publicação muda a situação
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

    /** Linha de {@code catalogo.template_estrutural_campo}. */
    @Entity(name = "TemplateEstruturalCampoEntity")
    @Table(schema = "catalogo", name = "template_estrutural_campo")
    static class Campo {

        @jakarta.persistence.EmbeddedId
        AssociacaoId id;

        @MapsId("idTemplate")
        @ManyToOne(fetch = FetchType.LAZY)
        @JoinColumn(name = "id_template_estrutural")
        TemplateEstruturalEntity template;

        @Column(name = "ordem")
        Short ordem;

        @Column(name = "posicao_indexador")
        Short posicaoIndexador;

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
