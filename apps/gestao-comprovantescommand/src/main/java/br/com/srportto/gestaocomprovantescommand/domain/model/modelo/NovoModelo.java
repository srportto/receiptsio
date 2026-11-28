package br.com.srportto.gestaocomprovantescommand.domain.model.modelo;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.CorpoCanonico;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoModelo;

/** Dados validados para criar um modelo. Todo modelo nasce em RASCUNHO; os templates são opcionais. */
public record NovoModelo(ChaveModelo chave, Descricao descricao, IdTemplate idTemplateEstrutural,
        IdTemplate idTemplateVariavel) implements CorpoCanonico {

    /** Valida os valores brutos acumulando em {@code validacao}; devolve null se algum for recusado. */
    public static NovoModelo de(Validacao validacao, String idModelo, Integer versao, String descricao,
            String idTemplateEstrutural, String idTemplateVariavel) {
        int marca = validacao.marca();
        ChaveModelo chave = ChaveModelo.de(validacao, idModelo, versao);
        Descricao texto = validacao.valor("descricao", () -> Descricao.obrigatoria(descricao));
        IdTemplate estrutural = validacao.opcional("idTemplateEstrutural", idTemplateEstrutural,
                () -> IdTemplate.de(idTemplateEstrutural));
        IdTemplate variavel = validacao.opcional("idTemplateVariavel", idTemplateVariavel,
                () -> IdTemplate.de(idTemplateVariavel));
        return validacao.semErrosDesde(marca) ? new NovoModelo(chave, texto, estrutural, variavel) : null;
    }

    public SituacaoModelo situacao() {
        return SituacaoModelo.RASCUNHO;
    }

    @Override
    public String canonico() {
        return CorpoCanonico.objeto("idModelo", chave.idModelo(), "versao", chave.versao().valor(),
                "descricao", descricao, "idTemplateEstrutural", idTemplateEstrutural,
                "idTemplateVariavel", idTemplateVariavel);
    }
}
