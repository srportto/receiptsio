package br.com.srportto.gestaocomprovantescommand.application.usecase;

import br.com.srportto.gestaocomprovantescommand.domain.exception.RecursoNaoEncontradoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ChaveIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.CorpoCanonico;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.Modelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.NomesAmbiguos;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.PublicarModeloUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Campos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.ChavesIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Modelos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.RepresentacaoCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesEstruturais;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesVariaveis;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;

/**
 * Publica um rascunho (design D3), numa transação só e nesta ordem: 0) idempotência (o replay devolve a resposta
 * gravada antes de qualquer checagem de ETag ou situação); 1) modelo travado: 404, 409 se não RASCUNHO, 412 se o
 * If-Match não for a versão de controle; 2) templates travados, estrutural e depois variável; 3) pré-condições
 * reunidas em 422; 4) templates RASCUNHO viram PUBLICADO; 5) modelo vira ATIVO (o trigger revalida).
 */
public class PublicarModeloService implements PublicarModeloUseCase {

    private final CriacaoIdempotente idempotencia;
    private final Modelos modelos;
    private final TemplatesEstruturais estruturais;
    private final TemplatesVariaveis variaveis;
    private final Campos campos;
    private final Clock relogio;
    private final RepresentacaoCriacao<Modelo> representacao;

    public PublicarModeloService(Transacao transacao, ChavesIdempotencia chaves, Modelos modelos,
            TemplatesEstruturais estruturais, TemplatesVariaveis variaveis, Campos campos, Clock relogio,
            RepresentacaoCriacao<Modelo> representacao) {
        this.idempotencia = new CriacaoIdempotente(transacao, chaves);
        this.modelos = modelos;
        this.estruturais = estruturais;
        this.variaveis = variaveis;
        this.campos = campos;
        this.relogio = relogio;
        this.representacao = representacao;
    }

    @Override
    public RespostaCriacao publicar(Comando comando) {
        var validacao = new Validacao();
        ChaveModelo chave = ChaveModelo.de(validacao, comando.idModelo(), comando.versao());
        // a rota leva o path: a mesma chave em outro rascunho é outra operação
        String rota = "POST /modelos/" + comando.idModelo() + "/versoes/" + comando.versao() + "/publicacao";
        var chaveIdempotencia = validacao.valor("Idempotency-Key",
                () -> new ChaveIdempotencia(rota, comando.idempotencyKey()));
        validacao.confirmar();
        // o hash do corpo canônico é o If-Match: outra versão pedida com a mesma chave é conflito de reutilização
        return idempotencia.executar(chaveIdempotencia, new CorpoPublicacao(comando.versaoEsperada()),
                () -> publicar(chave, comando.versaoEsperada()));
    }

    private RespostaCriacao publicar(ChaveModelo chave, long versaoEsperada) {
        Modelo atual = modelos.travarEBuscar(chave)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Modelo " + chave + " não encontrado"));
        atual.exigirRascunho();
        atual.conferirVersao(versaoEsperada);

        OffsetDateTime agora = OffsetDateTime.now(relogio);
        TemplateEstrutural estrutural = travarEstrutural(atual.idTemplateEstrutural());
        TemplateVariavel variavel = travarVariavel(atual.idTemplateVariavel());
        // campos dos dois templates, na mesma transação: a ambiguidade de nome é pré-condição da publicação (D5)
        var idsDosTemplates = new HashSet<IdCampo>();
        if (estrutural != null) {
            idsDosTemplates.addAll(estrutural.idsCampos());
        }
        if (variavel != null) {
            idsDosTemplates.addAll(variavel.idsCampos());
        }
        var camposDosTemplates = campos.buscarPorIds(idsDosTemplates);
        List<String> nomesAmbiguos = NomesAmbiguos.de(estrutural, variavel, camposDosTemplates);
        Modelo publicado = atual.publicar(estrutural, variavel, nomesAmbiguos, agora);

        if (estrutural != null && estrutural.situacao().editavel()) {
            estruturais.marcarPublicado(estrutural.idTemplate(), agora);
        }
        if (variavel != null && variavel.situacao().editavel()) {
            variaveis.marcarPublicado(variavel.idTemplate(), agora);
        }
        RespostaCriacao modeloSalvo = representacao.representar(modelos.publicar(publicado));
        // a publicação responde 200 e sem Location; corpo e ETag são os do modelo já ATIVO
        return new RespostaCriacao(200, null, modeloSalvo.etag(), modeloSalvo.corpo());
    }

    private TemplateEstrutural travarEstrutural(IdTemplate id) {
        return id == null ? null : estruturais.travarEBuscar(id).orElse(null);
    }

    private TemplateVariavel travarVariavel(IdTemplate id) {
        return id == null ? null : variaveis.travarEBuscar(id).orElse(null);
    }

    /** Forma canônica do hash: só o If-Match (versão esperada). */
    private record CorpoPublicacao(long versaoEsperada) implements CorpoCanonico {
        @Override
        public String canonico() {
            return CorpoCanonico.objeto("versaoEsperada", versaoEsperada);
        }
    }
}
