package br.com.srportto.gestaocomprovantescommand.domain.model.valor;

/** RASCUNHO = em construção e editável; ATIVO e INATIVO = publicado, imutável. Nenhuma rota desta API publica. */
public enum SituacaoModelo {
    RASCUNHO, ATIVO, INATIVO;

    public boolean editavel() {
        return this == RASCUNHO;
    }
}
