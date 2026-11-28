package br.com.srportto.gestaocomprovantescommand.domain.model.template;

/**
 * Item bruto da lista de associações, como chegou no corpo do PUT (tipos já conferidos pelo JSON estrito, valores
 * ainda não). A {@link ListaAssociacoes} valida a lista inteira e acumula os erros por item.
 */
public record EntradaAssociacao(Long idCampo, Integer ordem, Boolean aceitaNuloVazio, Integer posicaoIndexador,
        String descricaoCampoTemplate) {
}
