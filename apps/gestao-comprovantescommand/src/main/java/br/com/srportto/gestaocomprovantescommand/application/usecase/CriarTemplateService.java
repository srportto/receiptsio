package br.com.srportto.gestaocomprovantescommand.application.usecase;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ChaveIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.NovoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.CriarTemplateUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.ChavesIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.RepresentacaoCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;
import java.util.function.Function;

/**
 * Cria template em RASCUNHO, sem campos. O mesmo fluxo serve aos dois tipos; o que muda é a rota (escopo da chave
 * de idempotência), a gravação ({@code TemplatesEstruturais::criar} ou {@code TemplatesVariaveis::criar}) e a
 * representação.
 */
public class CriarTemplateService<T> implements CriarTemplateUseCase {

    public static final String ROTA_ESTRUTURAL = "POST /templates-estruturais";
    public static final String ROTA_VARIAVEL = "POST /templates-variaveis";

    private final String rota;
    private final CriacaoIdempotente idempotencia;
    private final Function<NovoTemplate, T> gravacao;
    private final RepresentacaoCriacao<T> representacao;

    public CriarTemplateService(String rota, Transacao transacao, ChavesIdempotencia chaves,
            Function<NovoTemplate, T> gravacao, RepresentacaoCriacao<T> representacao) {
        this.rota = rota;
        this.idempotencia = new CriacaoIdempotente(transacao, chaves);
        this.gravacao = gravacao;
        this.representacao = representacao;
    }

    @Override
    public RespostaCriacao criar(Comando comando) {
        var validacao = new Validacao();
        var chave = validacao.valor("Idempotency-Key", () -> new ChaveIdempotencia(rota, comando.idempotencyKey()));
        var novo = NovoTemplate.de(validacao, comando.nome(), comando.descricao());
        validacao.confirmar();
        return idempotencia.executar(chave, novo, () -> representacao.representar(gravacao.apply(novo)));
    }
}
