package br.com.srportto.gestaocomprovantescommand.domain.model.modelo;

import br.com.srportto.gestaocomprovantescommand.domain.model.Alteracao;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;

/** Merge patch validado do modelo: descrição (não anulável) e os dois templates (nulo = desvincular). */
public record AlteracaoModelo(Alteracao<Descricao> descricao, Alteracao<IdTemplate> idTemplateEstrutural,
        Alteracao<IdTemplate> idTemplateVariavel) {

    /** Valida os valores brutos acumulando em {@code validacao}; devolve null se algum for recusado. */
    public static AlteracaoModelo de(Validacao validacao, Alteracao<String> descricao,
            Alteracao<String> idTemplateEstrutural, Alteracao<String> idTemplateVariavel) {
        int marca = validacao.marca();
        if (!descricao.presente() && !idTemplateEstrutural.presente() && !idTemplateVariavel.presente()) {
            validacao.erro("corpo", "deve trazer ao menos uma propriedade");
        }
        if (descricao.limpa()) {
            validacao.erro("descricao", "não pode ser nula");
        }
        Alteracao<Descricao> novaDescricao =
                descricao.converter(texto -> validacao.valor("descricao", () -> Descricao.obrigatoria(texto)));
        Alteracao<IdTemplate> estrutural = idTemplateEstrutural.converter(
                texto -> validacao.valor("idTemplateEstrutural", () -> IdTemplate.de(texto)));
        Alteracao<IdTemplate> variavel = idTemplateVariavel.converter(
                texto -> validacao.valor("idTemplateVariavel", () -> IdTemplate.de(texto)));
        return validacao.semErrosDesde(marca) ? new AlteracaoModelo(novaDescricao, estrutural, variavel) : null;
    }

}
