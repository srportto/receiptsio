package br.com.srportto.gestaocomprovantesquery.domain.model;

import br.com.srportto.gestaocomprovantesquery.domain.exception.ParametrosInvalidosException;

/**
 * Consulta da listagem de templates (vale para os dois tipos): {@code situacao} do template e {@code nome} (contém,
 * sem distinguir maiúsculas, texto literal), opcionais, e a página. Nasce validada: {@link #de} acumula os erros.
 */
public record FiltroTemplates(SituacaoTemplate situacao, String nome, PageRequest pagina) {

    public static FiltroTemplates de(String situacao, String nome, String page, String size) {
        var validacao = new Validacao();
        var situacaoValida = validacao.situacaoTemplate(situacao);
        var nomeValido = validacao.nome(nome);
        int pageValida = validacao.page(page);
        int sizeValido = validacao.size(size);
        if (!validacao.erros().isEmpty()) {
            throw new ParametrosInvalidosException(validacao.erros());
        }
        return new FiltroTemplates(situacaoValida, nomeValido, new PageRequest(pageValida, sizeValido));
    }
}
