package br.com.srportto.gestaocomprovantescommand.domain.port.out;

import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.NovoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.SubstituicaoCampos;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import java.util.Optional;

/** Porta de saída dos templates variáveis (raiz + associações). */
public interface TemplatesVariaveis {

    boolean existe(IdTemplate idTemplate);

    Optional<TemplateVariavel> buscar(IdTemplate idTemplate);

    /** Grava em RASCUNHO, sem campos, com id UUIDv7 gerado na gravação. */
    TemplateVariavel criar(NovoTemplate novo);

    /** Aplica a diferença numa transação e sobe a versão do template mesmo que a raiz não mude. */
    TemplateVariavel substituirCampos(SubstituicaoCampos<TemplateVariavel, AssociacaoVariavel> substituicao);
}
