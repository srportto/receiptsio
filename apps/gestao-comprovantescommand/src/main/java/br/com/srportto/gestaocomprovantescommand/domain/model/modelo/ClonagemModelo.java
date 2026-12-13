package br.com.srportto.gestaocomprovantescommand.domain.model.modelo;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.CorpoCanonico;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;

/**
 * Corpo validado do clone. A {@code descricao} é opcional: ausente ({@code null}) faz o modelo novo herdar a da
 * origem; quando informada, não pode ser vazia nem só espaços.
 */
public record ClonagemModelo(Descricao descricao) implements CorpoCanonico {

    /** Valida o valor bruto acumulando em {@code validacao}; devolve null se ele for recusado. */
    public static ClonagemModelo de(Validacao validacao, String descricao) {
        int marca = validacao.marca();
        Descricao texto = validacao.opcional("descricao", descricao, () -> Descricao.obrigatoria(descricao));
        return validacao.semErrosDesde(marca) ? new ClonagemModelo(texto) : null;
    }

    /** Corpo canônico do replay: a descrição (ou nulo, que é diferente de informada). */
    @Override
    public String canonico() {
        return CorpoCanonico.objeto("descricao", descricao);
    }
}
