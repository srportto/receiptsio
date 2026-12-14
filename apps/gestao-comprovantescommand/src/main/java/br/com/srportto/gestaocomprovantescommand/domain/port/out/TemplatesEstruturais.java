package br.com.srportto.gestaocomprovantescommand.domain.port.out;

import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.SubstituicaoCampos;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import java.time.OffsetDateTime;
import java.util.Optional;

/** Porta de saída dos templates estruturais (raiz + associações). */
public interface TemplatesEstruturais extends Templates<TemplateEstrutural> {

    /** Grava nome/descrição (lock otimista) e devolve o template com a versão nova. */
    TemplateEstrutural alterar(TemplateEstrutural alterado);

    /** Aplica a diferença numa transação e sobe a versão do template mesmo que a raiz não mude. */
    TemplateEstrutural substituirCampos(SubstituicaoCampos<TemplateEstrutural, AssociacaoEstrutural> substituicao);

    /**
     * Carrega o template com {@code SELECT ... FOR UPDATE} e as associações (publicação, design D3 passo 2). Quem
     * edita o mesmo template fica enfileirado; vazio se não existe.
     */
    Optional<TemplateEstrutural> travarEBuscar(IdTemplate idTemplate);

    /**
     * Marca o template como PUBLICADO e sobe o {@code data_version} (publicação, passo 4). Só para template
     * RASCUNHO: quem chama já conferiu a situação, e o {@code UPDATE} não toca template já publicado.
     */
    void marcarPublicado(IdTemplate idTemplate, OffsetDateTime agora);
}
