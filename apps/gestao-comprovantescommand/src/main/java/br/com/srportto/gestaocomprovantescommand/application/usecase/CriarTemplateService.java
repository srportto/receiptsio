package br.com.srportto.gestaocomprovantescommand.application.usecase;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ReferenciaInexistenteException;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ChaveIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.DetalheTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.NovoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.Template;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.ErroValidacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.CriarTemplateUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Campos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.ChavesIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.RepresentacaoCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Templates;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;
import java.util.List;
import java.util.Map;

/**
 * Cria template em RASCUNHO. Sem origem, nasce sem campos. Com {@code idTemplateOrigem} (design D3), nasce com as
 * associações da origem, na mesma transação idempotente: confere a origem (422 se não existe ou é de outro tipo),
 * cria, copia e relê o template, e a resposta traz os campos copiados com nome e tipo. A origem não é alterada.
 *
 * <p>O mesmo fluxo serve aos dois tipos; o que muda é a rota (escopo da chave de idempotência), a porta
 * ({@code TemplatesEstruturais} ou {@code TemplatesVariaveis}, que é uma {@link Templates}) e a representação.
 */
public class CriarTemplateService<T extends Template> implements CriarTemplateUseCase {

    public static final String ROTA_ESTRUTURAL = "POST /templates-estruturais";
    public static final String ROTA_VARIAVEL = "POST /templates-variaveis";

    private final String rota;
    private final CriacaoIdempotente idempotencia;
    private final Templates<T> templates;
    private final Campos campos;
    private final RepresentacaoCriacao<DetalheTemplate<T>> representacao;

    public CriarTemplateService(String rota, Transacao transacao, ChavesIdempotencia chaves,
            Templates<T> templates, Campos campos, RepresentacaoCriacao<DetalheTemplate<T>> representacao) {
        this.rota = rota;
        this.idempotencia = new CriacaoIdempotente(transacao, chaves);
        this.templates = templates;
        this.campos = campos;
        this.representacao = representacao;
    }

    @Override
    public RespostaCriacao criar(Comando comando) {
        var validacao = new Validacao();
        var chave = validacao.valor("Idempotency-Key", () -> new ChaveIdempotencia(rota, comando.idempotencyKey()));
        var novo = NovoTemplate.de(validacao, comando.nome(), comando.descricao(), comando.idTemplateOrigem());
        validacao.confirmar();
        return idempotencia.executar(chave, novo, () -> representacao.representar(gravar(novo)));
    }

    private DetalheTemplate<T> gravar(NovoTemplate novo) {
        if (novo.idTemplateOrigem() == null) {
            return new DetalheTemplate<>(templates.criar(novo), Map.of());
        }
        IdTemplate origem = novo.idTemplateOrigem();
        if (!templates.existe(origem)) {
            throw new ReferenciaInexistenteException(
                    List.of(new ErroValidacao("idTemplateOrigem", "template " + origem + " não existe")));
        }
        IdTemplate destino = templates.criar(novo).idTemplate();
        templates.copiarAssociacoes(origem, destino);
        // releitura: a resposta traz os campos copiados, não o template vazio que acabou de ser inserido
        T copia = templates.buscar(destino).orElseThrow(
                () -> new IllegalStateException("template recém-criado " + destino + " não encontrado"));
        return new DetalheTemplate<>(copia, campos.buscarPorIds(copia.idsCampos()));
    }
}
