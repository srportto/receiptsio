package br.com.srportto.gestaocomprovantescommand.domain.model.template;

/** Resultado de substituir a lista: o template com a lista final e a diferença que o adaptador aplica. */
public record SubstituicaoCampos<T, A extends Associacao>(T template, Diferenca<A> diferenca) {
}
