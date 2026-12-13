package br.com.srportto.gestaocomprovantesquery.domain.exception;

import br.com.srportto.gestaocomprovantesquery.domain.model.IdTemplate;
import br.com.srportto.gestaocomprovantesquery.domain.model.TipoTemplate;

/** Não existe template do tipo pedido com o id informado (vira 404 na borda). */
public class TemplateNaoEncontradoException extends RuntimeException {

    public TemplateNaoEncontradoException(TipoTemplate tipo, IdTemplate id) {
        super("Não existe o template " + tipo.nome() + " " + id.valor() + ".");
    }
}
