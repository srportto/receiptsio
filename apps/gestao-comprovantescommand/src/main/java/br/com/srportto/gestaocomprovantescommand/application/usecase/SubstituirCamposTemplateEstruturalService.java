package br.com.srportto.gestaocomprovantescommand.application.usecase;

import br.com.srportto.gestaocomprovantescommand.domain.exception.RecursoNaoEncontradoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.DetalheTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.ListaAssociacoes;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.SubstituirCamposTemplateUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Campos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesEstruturais;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;
import java.time.Clock;
import java.time.OffsetDateTime;

/**
 * Substitui a lista de campos do template estrutural (design D5). Recusas: 400 (lista, antes do banco), 404, 412,
 * 409 (publicado), 422 (campo inexistente, apontando o item).
 */
public class SubstituirCamposTemplateEstruturalService implements SubstituirCamposTemplateUseCase<TemplateEstrutural> {

    private final Transacao transacao;
    private final TemplatesEstruturais templates;
    private final Campos campos;
    private final Clock relogio;

    public SubstituirCamposTemplateEstruturalService(Transacao transacao, TemplatesEstruturais templates,
            Campos campos, Clock relogio) {
        this.transacao = transacao;
        this.templates = templates;
        this.campos = campos;
        this.relogio = relogio;
    }

    @Override
    public DetalheTemplate<TemplateEstrutural> substituir(Comando comando) {
        var validacao = new Validacao();
        IdTemplate id = validacao.valor("idTemplate", () -> IdTemplate.de(comando.idTemplate()));
        var listaFinal = ListaAssociacoes.estrutural(validacao, comando.campos());
        validacao.confirmar();
        return transacao.executar(() -> {
            TemplateEstrutural atual = templates.buscar(id).orElseThrow(
                    () -> new RecursoNaoEncontradoException("Template estrutural " + id + " não encontrado"));
            atual.conferirVersao(comando.versaoEsperada());
            var substituicao = atual.substituirCampos(listaFinal, OffsetDateTime.now(relogio));
            var camposDaLista = Referencias.conferirCampos(campos, listaFinal);
            return new DetalheTemplate<>(templates.substituirCampos(substituicao), camposDaLista);
        });
    }
}
