package br.com.srportto.gestaocomprovantescommand.domain.model.valor;

/** RASCUNHO = editável; PUBLICADO = compõe ou compôs versão publicada e não muda mais (crie outro template). */
public enum SituacaoTemplate {
    RASCUNHO, PUBLICADO;

    public boolean editavel() {
        return this == RASCUNHO;
    }
}
