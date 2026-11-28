package br.com.srportto.gestaocomprovantescommand.domain.port.in;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;

/** POST /campos (idempotente). */
public interface CriarCampoUseCase {

    RespostaCriacao criar(Comando comando);

    /** Valores brutos da requisição; validados juntos, com todos os erros num 400. */
    record Comando(String idempotencyKey, String nomeCampo, String tipoDado, String descricaoBase) {
    }
}
