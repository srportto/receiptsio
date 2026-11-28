package br.com.srportto.gestaocomprovantescommand.application.usecase;

import br.com.srportto.gestaocomprovantescommand.domain.exception.RecursoNaoEncontradoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.DetalheTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.ListaAssociacoes;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.SubstituirCamposTemplateUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Campos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesVariaveis;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;
import java.time.Clock;
import java.time.OffsetDateTime;

/** Substitui a lista de campos do template variável (sem indexador). Recusas como no estrutural. */
public class SubstituirCamposTemplateVariavelService implements SubstituirCamposTemplateUseCase<TemplateVariavel> {

    private final Transacao transacao;
    private final TemplatesVariaveis templates;
    private final Campos campos;
    private final Clock relogio;

    public SubstituirCamposTemplateVariavelService(Transacao transacao, TemplatesVariaveis templates, Campos campos,
            Clock relogio) {
        this.transacao = transacao;
        this.templates = templates;
        this.campos = campos;
        this.relogio = relogio;
    }

    @Override
    public DetalheTemplate<TemplateVariavel> substituir(Comando comando) {
        var validacao = new Validacao();
        IdTemplate id = validacao.valor("idTemplate", () -> IdTemplate.de(comando.idTemplate()));
        var listaFinal = ListaAssociacoes.variavel(validacao, comando.campos());
        validacao.confirmar();
        return transacao.executar(() -> {
            TemplateVariavel atual = templates.buscar(id).orElseThrow(
                    () -> new RecursoNaoEncontradoException("Template variável " + id + " não encontrado"));
            atual.conferirVersao(comando.versaoEsperada());
            var substituicao = atual.substituirCampos(listaFinal, OffsetDateTime.now(relogio));
            var camposDaLista = Referencias.conferirCampos(campos, listaFinal);
            return new DetalheTemplate<>(templates.substituirCampos(substituicao), camposDaLista);
        });
    }
}
