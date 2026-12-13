package br.com.srportto.gestaocomprovantesquery.domain.model;

/** Modelo que referencia um template: só a chave e a situação. */
public record ModeloReferencia(String idModelo, int versao, Situacao situacao) {
}
