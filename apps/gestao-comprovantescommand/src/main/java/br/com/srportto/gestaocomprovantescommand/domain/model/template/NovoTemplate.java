package br.com.srportto.gestaocomprovantescommand.domain.model.template;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.CorpoCanonico;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Nome;

/** Dados validados para criar um template (estrutural ou variável): nasce em RASCUNHO, sem campos. */
public record NovoTemplate(Nome nome, Descricao descricao) implements CorpoCanonico {

    /** Valida os valores brutos acumulando em {@code validacao}; devolve null se algum for recusado. */
    public static NovoTemplate de(Validacao validacao, String nome, String descricao) {
        int marca = validacao.marca();
        Nome nomeValidado = validacao.valor("nome", () -> new Nome(nome));
        Descricao descricaoValidada = validacao.opcional("descricao", descricao, () -> new Descricao(descricao));
        return validacao.semErrosDesde(marca) ? new NovoTemplate(nomeValidado, descricaoValidada) : null;
    }

    @Override
    public String canonico() {
        return CorpoCanonico.objeto("nome", nome, "descricao", descricao);
    }
}
