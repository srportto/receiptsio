package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.io.Serializable;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Generated;

/** Linha de {@code catalogo.modelo}; templates referenciados só por id (design D1). */
@Entity
@Table(schema = "catalogo", name = "modelo")
class ModeloEntity {

    /** Chave natural (id_modelo, versao): não é atualizável pela role. */
    @Embeddable
    static class Chave implements Serializable {

        @Column(name = "id_modelo", updatable = false)
        String idModelo;

        @Column(name = "versao", updatable = false)
        Short versao;

        Chave() {
        }

        Chave(String idModelo, short versao) {
            this.idModelo = idModelo;
            this.versao = versao;
        }

        @Override
        public boolean equals(Object outro) {
            return outro instanceof Chave chave && Objects.equals(idModelo, chave.idModelo)
                    && Objects.equals(versao, chave.versao);
        }

        @Override
        public int hashCode() {
            return Objects.hash(idModelo, versao);
        }
    }

    @EmbeddedId
    Chave chave;

    @Column(name = "descricao")
    String descricao;

    // nenhuma rota publica: a situação só é escrita no INSERT (sempre RASCUNHO)
    @Column(name = "situacao", updatable = false)
    String situacao;

    @Column(name = "id_template_estrutural")
    UUID idTemplateEstrutural;

    @Column(name = "id_template_variavel")
    UUID idTemplateVariavel;

    @Version
    @Column(name = "data_version")
    Long dataVersion;

    @Generated
    @Column(name = "data_hora_criacao", insertable = false, updatable = false)
    OffsetDateTime dataHoraCriacao;

    @Column(name = "data_hora_atualizacao")
    OffsetDateTime dataHoraAtualizacao;
}
