package br.com.srportto.gestaocomprovantescommand.domain.model.modelo;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.CorpoCanonico;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Corpo validado do clone. A {@code descricao} é opcional: ausente ({@code null}) faz o modelo novo herdar a da
 * origem; quando informada, não pode ser vazia nem só espaços. Cada {@code idTemplate*} é opcional e independente: ausente
 * copia o template daquele tipo da origem; informado, referencia o template existente, sem cópia.
 */
public record ClonagemModelo(Descricao descricao, IdTemplate idTemplateEstrutural, IdTemplate idTemplateVariavel)
        implements CorpoCanonico {

    /** Corpo só com a descrição (sem templates informados). */
    public static ClonagemModelo de(Validacao validacao, String descricao) {
        return de(validacao, descricao, null, null);
    }

    /** Valida os valores brutos acumulando em {@code validacao}; devolve null se algum for recusado. */
    public static ClonagemModelo de(Validacao validacao, String descricao, String idTemplateEstrutural,
            String idTemplateVariavel) {
        int marca = validacao.marca();
        Descricao texto = validacao.opcional("descricao", descricao, () -> Descricao.obrigatoria(descricao));
        IdTemplate estrutural = validacao.opcional("idTemplateEstrutural", idTemplateEstrutural,
                () -> IdTemplate.de(idTemplateEstrutural));
        IdTemplate variavel = validacao.opcional("idTemplateVariavel", idTemplateVariavel,
                () -> IdTemplate.de(idTemplateVariavel));
        return validacao.semErrosDesde(marca) ? new ClonagemModelo(texto, estrutural, variavel) : null;
    }

    /**
     * Corpo canônico do replay: a descrição (ou nulo, que é diferente de informada). Os templates entram só quando
     * informados, para que o hash de um corpo sem eles não mude (design D4).
     */
    @Override
    public String canonico() {
        List<Object> propriedades = new ArrayList<>(Arrays.asList("descricao", descricao));
        if (idTemplateEstrutural != null) {
            propriedades.addAll(List.of("idTemplateEstrutural", idTemplateEstrutural));
        }
        if (idTemplateVariavel != null) {
            propriedades.addAll(List.of("idTemplateVariavel", idTemplateVariavel));
        }
        return CorpoCanonico.objeto(propriedades.toArray());
    }
}
