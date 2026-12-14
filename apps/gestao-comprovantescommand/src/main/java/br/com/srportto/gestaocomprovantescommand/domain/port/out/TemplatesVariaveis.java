package br.com.srportto.gestaocomprovantescommand.domain.port.out;

import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.SubstituicaoCampos;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import java.time.OffsetDateTime;
import java.util.Optional;

/** Porta de saída dos templates variáveis (raiz + associações). */
public interface TemplatesVariaveis extends Templates<TemplateVariavel> {

    /** Grava nome/descrição (lock otimista) e devolve o template com a versão nova. */
    TemplateVariavel alterar(TemplateVariavel alterado);

    /** Aplica a diferença numa transação e sobe a versão do template mesmo que a raiz não mude. */
    TemplateVariavel substituirCampos(SubstituicaoCampos<TemplateVariavel, AssociacaoVariavel> substituicao);

    /**
     * Carrega o template com {@code SELECT ... FOR UPDATE} e as associações (publicação, design D3 passo 2). Quem
     * edita o mesmo template fica enfileirado; vazio se não existe.
     */
    Optional<TemplateVariavel> travarEBuscar(IdTemplate idTemplate);

    /**
     * Marca o template como PUBLICADO e sobe o {@code data_version} (publicação, passo 4). Só para template
     * RASCUNHO: quem chama já conferiu a situação, e o {@code UPDATE} não toca template já publicado.
     */
    void marcarPublicado(IdTemplate idTemplate, OffsetDateTime agora);
}
