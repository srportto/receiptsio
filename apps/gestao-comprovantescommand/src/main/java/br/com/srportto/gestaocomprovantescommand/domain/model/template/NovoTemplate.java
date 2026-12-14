package br.com.srportto.gestaocomprovantescommand.domain.model.template;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.CorpoCanonico;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Nome;

/**
 * Dados validados para criar um template (estrutural ou variável): nasce em RASCUNHO. Sem {@code idTemplateOrigem}, sem
 * campos; com ela, recebe as associações da origem (mesmo tipo), copiadas pelo caso de uso na mesma transação.
 */
public record NovoTemplate(Nome nome, Descricao descricao, IdTemplate idTemplateOrigem) implements CorpoCanonico {

    /** Criação sem origem: template vazio. */
    public NovoTemplate(Nome nome, Descricao descricao) {
        this(nome, descricao, null);
    }

    /** Valida os valores brutos acumulando em {@code validacao}; devolve null se algum for recusado. */
    public static NovoTemplate de(Validacao validacao, String nome, String descricao) {
        return de(validacao, nome, descricao, null);
    }

    /** Como {@link #de(Validacao, String, String)}, com a origem bruta ({@code null} = sem origem). */
    public static NovoTemplate de(Validacao validacao, String nome, String descricao, String idTemplateOrigem) {
        int marca = validacao.marca();
        Nome nomeValidado = validacao.valor("nome", () -> new Nome(nome));
        Descricao descricaoValidada = validacao.opcional("descricao", descricao, () -> new Descricao(descricao));
        IdTemplate origem = validacao.opcional("idTemplateOrigem", idTemplateOrigem,
                () -> IdTemplate.de(idTemplateOrigem));
        return validacao.semErrosDesde(marca) ? new NovoTemplate(nomeValidado, descricaoValidada, origem) : null;
    }

    /**
     * Corpo canônico do replay. A origem só entra quando informada: o hash de um pedido sem ela continua igual ao de
     * antes dela existir, e um retry que atravesse o deploy recebe a resposta original (design D4).
     */
    @Override
    public String canonico() {
        if (idTemplateOrigem == null) {
            return CorpoCanonico.objeto("nome", nome, "descricao", descricao);
        }
        return CorpoCanonico.objeto("nome", nome, "descricao", descricao, "idTemplateOrigem", idTemplateOrigem);
    }
}
