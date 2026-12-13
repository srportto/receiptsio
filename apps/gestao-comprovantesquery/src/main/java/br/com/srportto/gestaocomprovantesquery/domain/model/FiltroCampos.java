package br.com.srportto.gestaocomprovantesquery.domain.model;

import br.com.srportto.gestaocomprovantesquery.domain.exception.ParametrosInvalidosException;

/**
 * Consulta da listagem de campos: {@code nome} (contém, sem distinguir maiúsculas, texto literal) e {@code tipoDado},
 * opcionais (nulo = não filtra), e a página. Nasce validada: {@link #de} acumula todos os erros.
 */
public record FiltroCampos(String nome, TipoDado tipoDado, PageRequest pagina) {

    public static FiltroCampos de(String nome, String tipoDado, String page, String size) {
        var validacao = new Validacao();
        var nomeValido = validacao.nome(nome);
        var tipoValido = validacao.tipoDado(tipoDado);
        int pageValida = validacao.page(page);
        int sizeValido = validacao.size(size);
        if (!validacao.erros().isEmpty()) {
            throw new ParametrosInvalidosException(validacao.erros());
        }
        return new FiltroCampos(nomeValido, tipoValido, new PageRequest(pageValida, sizeValido));
    }
}
