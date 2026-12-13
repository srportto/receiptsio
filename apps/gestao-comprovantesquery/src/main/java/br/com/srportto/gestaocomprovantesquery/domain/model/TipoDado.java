package br.com.srportto.gestaocomprovantesquery.domain.model;

/** Domínio fechado do tipo de dado de um campo (mesmo CHECK de {@code catalogo.campo.tipo_dado}). */
public enum TipoDado {
    TEXTO, INTEIRO, DECIMAL, DATA, DATA_HORA, BOOLEANO, UUID
}
