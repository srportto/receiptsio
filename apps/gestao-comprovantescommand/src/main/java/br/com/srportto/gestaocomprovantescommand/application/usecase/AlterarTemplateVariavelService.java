package br.com.srportto.gestaocomprovantescommand.application.usecase;

import br.com.srportto.gestaocomprovantescommand.domain.exception.RecursoNaoEncontradoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AlteracaoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.DetalheTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.AlterarTemplateVariavelUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Campos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesVariaveis;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;
import java.time.Clock;
import java.time.OffsetDateTime;

/**
 * Renomeia/redescreve template variável em RASCUNHO. Irmão de {@link AlterarTemplateEstruturalService} (design D6):
 * a semântica é a mesma; duplicar ~30 linhas evitou genérico sobre as duas portas de saída.
 * Recusas: 400, 404, 412 (If-Match), 409 (publicado).
 */
public class AlterarTemplateVariavelService implements AlterarTemplateVariavelUseCase {

    private final Transacao transacao;
    private final TemplatesVariaveis templates;
    private final Campos campos;
    private final Clock relogio;

    public AlterarTemplateVariavelService(Transacao transacao, TemplatesVariaveis templates, Campos campos,
            Clock relogio) {
        this.transacao = transacao;
        this.templates = templates;
        this.campos = campos;
        this.relogio = relogio;
    }

    @Override
    public DetalheTemplate<TemplateVariavel> alterar(Comando comando) {
        var validacao = new Validacao();
        IdTemplate id = validacao.valor("idTemplate", () -> IdTemplate.de(comando.idTemplate()));
        var alteracao = AlteracaoTemplate.de(validacao, comando.nome(), comando.descricao());
        validacao.confirmar();
        return transacao.executar(() -> {
            TemplateVariavel atual = templates.buscar(id).orElseThrow(
                    () -> new RecursoNaoEncontradoException("Template variável " + id + " não encontrado"));
            atual.conferirVersao(comando.versaoEsperada());
            TemplateVariavel salvo = templates.alterar(atual.alterar(alteracao, OffsetDateTime.now(relogio)));
            return new DetalheTemplate<>(salvo, campos.buscarPorIds(salvo.idsCampos()));
        });
    }
}
