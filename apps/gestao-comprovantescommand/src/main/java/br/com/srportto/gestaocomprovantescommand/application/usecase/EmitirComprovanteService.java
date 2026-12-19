package br.com.srportto.gestaocomprovantescommand.application.usecase;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ModeloAmbiguoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ModeloNaoAtivoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.RecursoNaoEncontradoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.comprovante.ComposicaoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.comprovante.Comprovante;
import br.com.srportto.gestaocomprovantescommand.domain.model.comprovante.NovoComprovante;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ChaveIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.Associacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.NomesAmbiguos;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.EmitirComprovanteUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Campos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.ChavesIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Comprovantes;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Modelos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.RepresentacaoCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesEstruturais;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesVariaveis;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Emite comprovante de um modelo ATIVO: valida o corpo, reserva a chave de idempotência (design D5) e, dentro da
 * MESMA transação (D8), confere as pré-condições do modelo, valida os {@code valores} contra a composição e grava o
 * comprovante com os indexadores desnormalizados (D3). Erro de negócio desfaz a transação inteira: a reserva da chave
 * também é desfeita, e a mesma chave pode ser reutilizada em uma nova tentativa.
 */
public class EmitirComprovanteService implements EmitirComprovanteUseCase {

    static final String ROTA = "POST /comprovantes";

    private final CriacaoIdempotente idempotencia;
    private final Modelos modelos;
    private final TemplatesEstruturais templatesEstruturais;
    private final TemplatesVariaveis templatesVariaveis;
    private final Campos campos;
    private final Comprovantes comprovantes;
    private final RepresentacaoCriacao<Comprovante> representacao;

    public EmitirComprovanteService(Transacao transacao, ChavesIdempotencia chaves, Modelos modelos,
            TemplatesEstruturais templatesEstruturais, TemplatesVariaveis templatesVariaveis, Campos campos,
            Comprovantes comprovantes, RepresentacaoCriacao<Comprovante> representacao) {
        this.idempotencia = new CriacaoIdempotente(transacao, chaves);
        this.modelos = modelos;
        this.templatesEstruturais = templatesEstruturais;
        this.templatesVariaveis = templatesVariaveis;
        this.campos = campos;
        this.comprovantes = comprovantes;
        this.representacao = representacao;
    }

    @Override
    public RespostaCriacao emitir(Comando comando) {
        // formato do corpo e da chave antes de gastar a idempotência
        var validacao = new Validacao();
        var chave = validacao.valor("Idempotency-Key", () -> new ChaveIdempotencia(ROTA, comando.idempotencyKey()));
        var chaveModelo = ChaveModelo.de(validacao, comando.idModelo(), comando.versao());
        validacao.confirmar();
        return idempotencia.executar(chave, comando, () -> emitir(chaveModelo, comando.valores()));
    }

    /** Roda dentro da transação da criação idempotente (D8): leituras do catálogo e INSERT na mesma conexão. */
    private RespostaCriacao emitir(ChaveModelo chave, Map<String, Object> valores) {
        var modelo = modelos.buscar(chave)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Não existe o modelo " + chave.idModelo().valor() + " versão "
                                + chave.versao().valor() + "."));
        // situação diferente de ATIVO (inclusive versão retirada com outra ativa) é 409
        if (modelo.situacao() != SituacaoModelo.ATIVO) {
            throw new ModeloNaoAtivoException("O modelo " + chave.idModelo().valor() + " versão "
                    + chave.versao().valor() + " não está ATIVO e não pode emitir comprovante.");
        }
        var estrutural = templatesEstruturais.buscar(modelo.idTemplateEstrutural())
                .orElseThrow(() -> new IllegalStateException(
                        "template estrutural " + modelo.idTemplateEstrutural() + " do modelo não foi encontrado"));
        var variavel = templatesVariaveis.buscar(modelo.idTemplateVariavel())
                .orElseThrow(() -> new IllegalStateException(
                        "template variável " + modelo.idTemplateVariavel() + " do modelo não foi encontrado"));
        var camposDoModelo = campos.buscarPorIds(idsDosTemplates(estrutural.idsCampos(), variavel.idsCampos()));
        // nome repetido com campos diferentes: a composição não teria um campo por nome (D5). Modelo publicado antes
        // da regra de publicação responde 409 e é preciso clonar e publicar de novo sem a ambiguidade
        var ambiguos = NomesAmbiguos.de(estrutural, variavel, camposDoModelo);
        if (!ambiguos.isEmpty()) {
            throw new ModeloAmbiguoException("O modelo " + chave.idModelo().valor() + " versão "
                    + chave.versao().valor() + " tem campos diferentes com o mesmo nome ("
                    + String.join(", ", ambiguos) + ") e não pode emitir comprovante.");
        }
        var composicao = ComposicaoModelo.de(estrutural, variavel, camposDoModelo);

        var validacao = new Validacao();
        var aceitos = composicao.aceitar(validacao, valores);
        validacao.confirmar();

        var novo = new NovoComprovante(chave, aceitos, composicao.indexadores(aceitos));
        return representacao.representar(comprovantes.gravar(novo));
    }

    private static Set<IdCampo> idsDosTemplates(Set<IdCampo> estrutural, Set<IdCampo> variavel) {
        return Stream.concat(estrutural.stream(), variavel.stream()).collect(Collectors.toUnmodifiableSet());
    }
}