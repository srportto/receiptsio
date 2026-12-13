package br.com.srportto.gestaocomprovantescommand.application.usecase;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ModeloJaExisteException;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ChaveIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.Modelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.NovoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Versao;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.CriarModeloUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.ChavesIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Modelos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.RepresentacaoCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesEstruturais;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesVariaveis;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;

/**
 * Cria a versão 1 de um idModelo novo em RASCUNHO. Sob o lock do idModelo ({@link Modelos#travarEObterMaiorVersao}),
 * qualquer versão existente já é 409 (a criação de outra versão é o clone). 422 se um template informado não existe.
 * Referenciar template PUBLICADO é permitido e não o altera.
 */
public class CriarModeloService implements CriarModeloUseCase {

    static final String ROTA = "POST /modelos";

    private final CriacaoIdempotente idempotencia;
    private final Modelos modelos;
    private final TemplatesEstruturais templatesEstruturais;
    private final TemplatesVariaveis templatesVariaveis;
    private final RepresentacaoCriacao<Modelo> representacao;

    public CriarModeloService(Transacao transacao, ChavesIdempotencia chaves, Modelos modelos,
            TemplatesEstruturais templatesEstruturais, TemplatesVariaveis templatesVariaveis,
            RepresentacaoCriacao<Modelo> representacao) {
        this.idempotencia = new CriacaoIdempotente(transacao, chaves);
        this.modelos = modelos;
        this.templatesEstruturais = templatesEstruturais;
        this.templatesVariaveis = templatesVariaveis;
        this.representacao = representacao;
    }

    @Override
    public RespostaCriacao criar(Comando comando) {
        var validacao = new Validacao();
        var chave = validacao.valor("Idempotency-Key", () -> new ChaveIdempotencia(ROTA, comando.idempotencyKey()));
        var novo = NovoModelo.de(validacao, comando.idModelo(), comando.descricao(),
                comando.idTemplateEstrutural(), comando.idTemplateVariavel());
        validacao.confirmar();
        return idempotencia.executar(chave, novo, () -> criarModelo(novo));
    }

    private RespostaCriacao criarModelo(NovoModelo novo) {
        // o lock do idModelo é tomado aqui, dentro da transação da criação: a checagem e o INSERT ficam atômicos
        if (modelos.travarEObterMaiorVersao(novo.idModelo()).isPresent()) {
            throw new ModeloJaExisteException(novo.idModelo().valor());
        }
        Referencias.conferirTemplates(templatesEstruturais, templatesVariaveis,
                novo.idTemplateEstrutural(), novo.idTemplateVariavel());
        var chave = new ChaveModelo(novo.idModelo(), new Versao(Versao.MINIMA));
        return representacao.representar(modelos.criar(chave, novo));
    }
}
