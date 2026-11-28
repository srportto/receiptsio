package br.com.srportto.gestaocomprovantescommand.domain.model.campo;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.CorpoCanonico;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Nome;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.TipoDado;

/** Dados validados para criar um campo; o id vem do banco (identity). */
public record NovoCampo(Nome nomeCampo, TipoDado tipoDado, Descricao descricaoBase) implements CorpoCanonico {

    /** Valida os valores brutos acumulando em {@code validacao}; devolve null se algum for recusado. */
    public static NovoCampo de(Validacao validacao, String nomeCampo, String tipoDado, String descricaoBase) {
        int marca = validacao.marca();
        Nome nome = validacao.valor("nomeCampo", () -> new Nome(nomeCampo));
        TipoDado tipo = validacao.valor("tipoDado", () -> TipoDado.de(tipoDado));
        Descricao descricao = validacao.opcional("descricaoBase", descricaoBase, () -> new Descricao(descricaoBase));
        return validacao.semErrosDesde(marca) ? new NovoCampo(nome, tipo, descricao) : null;
    }

    @Override
    public String canonico() {
        return CorpoCanonico.objeto("nomeCampo", nomeCampo, "tipoDado", tipoDado.name(),
                "descricaoBase", descricaoBase);
    }
}
