package br.com.srportto.gestaocomprovantescommand.domain.model.template;

import br.com.srportto.gestaocomprovantescommand.domain.model.Alteracao;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Nome;

/** Merge patch validado do template: nome (não anulável) e descrição (nula limpa). */
public record AlteracaoTemplate(Alteracao<Nome> nome, Alteracao<Descricao> descricao) {

    /** Valida os valores brutos acumulando em {@code validacao}; devolve null se algum for recusado. */
    public static AlteracaoTemplate de(Validacao validacao, Alteracao<String> nome, Alteracao<String> descricao) {
        int marca = validacao.marca();
        if (!nome.presente() && !descricao.presente()) {
            validacao.erro("corpo", "deve trazer ao menos uma propriedade");
        }
        if (nome.limpa()) {
            validacao.erro("nome", "não pode ser nulo");
        }
        Alteracao<Nome> novoNome = nome.converter(texto -> validacao.valor("nome", () -> new Nome(texto)));
        Alteracao<Descricao> novaDescricao =
                descricao.converter(texto -> validacao.valor("descricao", () -> new Descricao(texto)));
        return validacao.semErrosDesde(marca) ? new AlteracaoTemplate(novoNome, novaDescricao) : null;
    }
}
