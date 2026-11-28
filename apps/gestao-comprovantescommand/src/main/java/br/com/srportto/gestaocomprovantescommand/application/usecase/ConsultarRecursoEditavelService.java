package br.com.srportto.gestaocomprovantescommand.application.usecase;

import br.com.srportto.gestaocomprovantescommand.domain.exception.RecursoNaoEncontradoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.campo.Campo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.Modelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.DetalheTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.ConsultarRecursoEditavelUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Campos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Modelos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesEstruturais;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesVariaveis;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;

/** GETs dos recursos editáveis, em transação somente leitura. Parâmetro de path inválido: 400; ausente: 404. */
public class ConsultarRecursoEditavelService implements ConsultarRecursoEditavelUseCase {

    private final Transacao transacao;
    private final Campos campos;
    private final Modelos modelos;
    private final TemplatesEstruturais templatesEstruturais;
    private final TemplatesVariaveis templatesVariaveis;

    public ConsultarRecursoEditavelService(Transacao transacao, Campos campos, Modelos modelos,
            TemplatesEstruturais templatesEstruturais, TemplatesVariaveis templatesVariaveis) {
        this.transacao = transacao;
        this.campos = campos;
        this.modelos = modelos;
        this.templatesEstruturais = templatesEstruturais;
        this.templatesVariaveis = templatesVariaveis;
    }

    @Override
    public Campo campo(Long idCampo) {
        var validacao = new Validacao();
        IdCampo id = validacao.valor("idCampo", () -> IdCampo.de(idCampo));
        validacao.confirmar();
        return transacao.consultar(() -> campos.buscar(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Campo " + id + " não encontrado")));
    }

    @Override
    public Modelo modelo(String idModelo, Integer versao) {
        var validacao = new Validacao();
        ChaveModelo chave = ChaveModelo.de(validacao, idModelo, versao);
        validacao.confirmar();
        return transacao.consultar(() -> modelos.buscar(chave)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Modelo " + chave + " não encontrado")));
    }

    @Override
    public DetalheTemplate<TemplateEstrutural> templateEstrutural(String idTemplate) {
        IdTemplate id = idTemplate(idTemplate);
        return transacao.consultar(() -> {
            TemplateEstrutural template = templatesEstruturais.buscar(id).orElseThrow(
                    () -> new RecursoNaoEncontradoException("Template estrutural " + id + " não encontrado"));
            return new DetalheTemplate<>(template, campos.buscarPorIds(template.idsCampos()));
        });
    }

    @Override
    public DetalheTemplate<TemplateVariavel> templateVariavel(String idTemplate) {
        IdTemplate id = idTemplate(idTemplate);
        return transacao.consultar(() -> {
            TemplateVariavel template = templatesVariaveis.buscar(id).orElseThrow(
                    () -> new RecursoNaoEncontradoException("Template variável " + id + " não encontrado"));
            return new DetalheTemplate<>(template, campos.buscarPorIds(template.idsCampos()));
        });
    }

    private static IdTemplate idTemplate(String bruto) {
        var validacao = new Validacao();
        IdTemplate id = validacao.valor("idTemplate", () -> IdTemplate.de(bruto));
        validacao.confirmar();
        return id;
    }
}
