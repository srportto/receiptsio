package br.com.srportto.gestaocomprovantescommand.application.usecase;

import br.com.srportto.gestaocomprovantescommand.domain.exception.RecursoNaoEncontradoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AlteracaoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.DetalheTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.AlterarTemplateEstruturalUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Campos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesEstruturais;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;
import java.time.Clock;
import java.time.OffsetDateTime;

/** Renomeia/redescreve template estrutural em RASCUNHO. Recusas: 400, 404, 412 (If-Match), 409 (publicado). */
public class AlterarTemplateEstruturalService implements AlterarTemplateEstruturalUseCase {

    private final Transacao transacao;
    private final TemplatesEstruturais templates;
    private final Campos campos;
    private final Clock relogio;

    public AlterarTemplateEstruturalService(Transacao transacao, TemplatesEstruturais templates, Campos campos,
            Clock relogio) {
        this.transacao = transacao;
        this.templates = templates;
        this.campos = campos;
        this.relogio = relogio;
    }

    @Override
    public DetalheTemplate<TemplateEstrutural> alterar(Comando comando) {
        var validacao = new Validacao();
        IdTemplate id = validacao.valor("idTemplate", () -> IdTemplate.de(comando.idTemplate()));
        var alteracao = AlteracaoTemplate.de(validacao, comando.nome(), comando.descricao());
        validacao.confirmar();
        return transacao.executar(() -> {
            TemplateEstrutural atual = templates.buscar(id).orElseThrow(
                    () -> new RecursoNaoEncontradoException("Template estrutural " + id + " não encontrado"));
            atual.conferirVersao(comando.versaoEsperada());
            TemplateEstrutural salvo = templates.alterar(atual.alterar(alteracao, OffsetDateTime.now(relogio)));
            return new DetalheTemplate<>(salvo, campos.buscarPorIds(salvo.idsCampos()));
        });
    }
}
