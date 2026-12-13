package br.com.srportto.gestaocomprovantescommand.domain.port.in;

import br.com.srportto.gestaocomprovantescommand.domain.model.Alteracao;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.DetalheTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;

/** PATCH /templates-variaveis/{idTemplate} (JSON Merge Patch, If-Match obrigatório). */
public interface AlterarTemplateVariavelUseCase {

    DetalheTemplate<TemplateVariavel> alterar(Comando comando);

    record Comando(String idTemplate, long versaoEsperada, Alteracao<String> nome, Alteracao<String> descricao) {
    }
}
