package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/**
 * Chave das associações (template, campo). A coluna do template vem do {@code @JoinColumn} via {@code @MapsId}
 * ({@code id_template_estrutural} ou {@code id_template_variavel}); a do campo é comum.
 */
@Embeddable
class AssociacaoId implements Serializable {

    UUID idTemplate;

    @Column(name = "id_campo")
    Long idCampo;

    AssociacaoId() {
    }

    AssociacaoId(UUID idTemplate, Long idCampo) {
        this.idTemplate = idTemplate;
        this.idCampo = idCampo;
    }

    @Override
    public boolean equals(Object outro) {
        return outro instanceof AssociacaoId id && Objects.equals(idTemplate, id.idTemplate)
                && Objects.equals(idCampo, id.idCampo);
    }

    @Override
    public int hashCode() {
        return Objects.hash(idTemplate, idCampo);
    }
}
