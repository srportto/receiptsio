package br.com.srportto.gestaocomprovantescommand.domain.model.modelo;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.CorpoCanonico;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoModelo;

/**
 * Dados validados para criar um modelo, sem versão: quem decide a versão é o servidor, sob o lock do idModelo (1 se
 * o idModelo é novo; 409 se já existe). Todo modelo nasce em RASCUNHO; os templates são opcionais.
 */
public record NovoModelo(IdModelo idModelo, Descricao descricao, IdTemplate idTemplateEstrutural,
        IdTemplate idTemplateVariavel) implements CorpoCanonico {

    /** Valida os valores brutos acumulando em {@code validacao}; devolve null se algum for recusado. */
    public static NovoModelo de(Validacao validacao, String idModelo, String descricao, String idTemplateEstrutural,
            String idTemplateVariavel) {
        int marca = validacao.marca();
        IdModelo id = validacao.valor("idModelo", () -> new IdModelo(idModelo));
        Descricao texto = validacao.valor("descricao", () -> Descricao.obrigatoria(descricao));
        IdTemplate estrutural = validacao.opcional("idTemplateEstrutural", idTemplateEstrutural,
                () -> IdTemplate.de(idTemplateEstrutural));
        IdTemplate variavel = validacao.opcional("idTemplateVariavel", idTemplateVariavel,
                () -> IdTemplate.de(idTemplateVariavel));
        return validacao.semErrosDesde(marca) ? new NovoModelo(id, texto, estrutural, variavel) : null;
    }

    public SituacaoModelo situacao() {
        return SituacaoModelo.RASCUNHO;
    }

    /** Corpo canônico do replay de idempotência: a versão não entra, pois não é entrada do cliente. */
    @Override
    public String canonico() {
        return CorpoCanonico.objeto("idModelo", idModelo, "descricao", descricao,
                "idTemplateEstrutural", idTemplateEstrutural, "idTemplateVariavel", idTemplateVariavel);
    }
}
