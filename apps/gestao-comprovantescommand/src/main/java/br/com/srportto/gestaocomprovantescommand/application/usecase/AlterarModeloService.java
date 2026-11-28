package br.com.srportto.gestaocomprovantescommand.application.usecase;

import br.com.srportto.gestaocomprovantescommand.domain.exception.RecursoNaoEncontradoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.AlteracaoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.Modelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.AlterarModeloUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Modelos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesEstruturais;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesVariaveis;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;
import java.time.Clock;
import java.time.OffsetDateTime;

/** Altera modelo em RASCUNHO. Ordem das recusas: 400, 404, 412 (If-Match), 409 (publicado), 422 (template). */
public class AlterarModeloService implements AlterarModeloUseCase {

    private final Transacao transacao;
    private final Modelos modelos;
    private final TemplatesEstruturais templatesEstruturais;
    private final TemplatesVariaveis templatesVariaveis;
    private final Clock relogio;

    public AlterarModeloService(Transacao transacao, Modelos modelos, TemplatesEstruturais templatesEstruturais,
            TemplatesVariaveis templatesVariaveis, Clock relogio) {
        this.transacao = transacao;
        this.modelos = modelos;
        this.templatesEstruturais = templatesEstruturais;
        this.templatesVariaveis = templatesVariaveis;
        this.relogio = relogio;
    }

    @Override
    public Modelo alterar(Comando comando) {
        var validacao = new Validacao();
        ChaveModelo chave = ChaveModelo.de(validacao, comando.idModelo(), comando.versao());
        var alteracao = AlteracaoModelo.de(validacao, comando.descricao(), comando.idTemplateEstrutural(),
                comando.idTemplateVariavel());
        validacao.confirmar();
        return transacao.executar(() -> {
            Modelo atual = modelos.buscar(chave)
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Modelo " + chave + " não encontrado"));
            atual.conferirVersao(comando.versaoEsperada());
            Modelo alterado = atual.alterar(alteracao, OffsetDateTime.now(relogio));
            Referencias.conferirTemplates(templatesEstruturais, templatesVariaveis,
                    alteracao.idTemplateEstrutural().novoValor(), alteracao.idTemplateVariavel().novoValor());
            return modelos.alterar(alterado);
        });
    }
}
