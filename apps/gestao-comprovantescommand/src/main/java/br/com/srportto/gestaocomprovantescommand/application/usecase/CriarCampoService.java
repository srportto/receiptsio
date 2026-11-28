package br.com.srportto.gestaocomprovantescommand.application.usecase;

import br.com.srportto.gestaocomprovantescommand.domain.exception.CampoJaExisteException;
import br.com.srportto.gestaocomprovantescommand.domain.model.campo.Campo;
import br.com.srportto.gestaocomprovantescommand.domain.model.campo.NovoCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ChaveIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.CriarCampoUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Campos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.ChavesIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.RepresentacaoCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;

/** Cria campo: nome (sem distinguir maiúsculas) + tipo únicos; 409 se repetido. */
public class CriarCampoService implements CriarCampoUseCase {

    static final String ROTA = "POST /campos";

    private final CriacaoIdempotente idempotencia;
    private final Campos campos;
    private final RepresentacaoCriacao<Campo> representacao;

    public CriarCampoService(Transacao transacao, ChavesIdempotencia chaves, Campos campos,
            RepresentacaoCriacao<Campo> representacao) {
        this.idempotencia = new CriacaoIdempotente(transacao, chaves);
        this.campos = campos;
        this.representacao = representacao;
    }

    @Override
    public RespostaCriacao criar(Comando comando) {
        var validacao = new Validacao();
        var chave = validacao.valor("Idempotency-Key", () -> new ChaveIdempotencia(ROTA, comando.idempotencyKey()));
        var novo = NovoCampo.de(validacao, comando.nomeCampo(), comando.tipoDado(), comando.descricaoBase());
        validacao.confirmar();
        return idempotencia.executar(chave, novo, () -> criarCampo(novo));
    }

    private RespostaCriacao criarCampo(NovoCampo novo) {
        if (campos.existeComNomeETipo(novo.nomeCampo(), novo.tipoDado())) {
            throw new CampoJaExisteException(novo.nomeCampo().valor(), novo.tipoDado().name());
        }
        return representacao.representar(campos.criar(novo));
    }
}
