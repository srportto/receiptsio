package br.com.srportto.gestaocomprovantescommand.domain.port.out;

import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.NovoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.SubstituicaoCampos;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import java.util.Optional;

/** Porta de saída dos templates estruturais (raiz + associações). */
public interface TemplatesEstruturais {

    boolean existe(IdTemplate idTemplate);

    Optional<TemplateEstrutural> buscar(IdTemplate idTemplate);

    /** Grava em RASCUNHO, sem campos, com id UUIDv7 gerado na gravação. */
    TemplateEstrutural criar(NovoTemplate novo);

    /** Grava nome/descrição (lock otimista) e devolve o template com a versão nova. */
    TemplateEstrutural alterar(TemplateEstrutural alterado);

    /** Aplica a diferença numa transação e sobe a versão do template mesmo que a raiz não mude. */
    TemplateEstrutural substituirCampos(SubstituicaoCampos<TemplateEstrutural, AssociacaoEstrutural> substituicao);
}
