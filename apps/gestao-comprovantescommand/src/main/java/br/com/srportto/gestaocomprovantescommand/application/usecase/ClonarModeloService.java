package br.com.srportto.gestaocomprovantescommand.application.usecase;

import br.com.srportto.gestaocomprovantescommand.domain.exception.RecursoNaoEncontradoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ChaveIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.ClonagemModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.Modelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.NovoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.NomeCopia;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.NovoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Versao;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.ClonarModeloUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.ChavesIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Modelos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.RepresentacaoCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesEstruturais;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesVariaveis;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;

/**
 * Clona uma versão numa nova versão em RASCUNHO (design D2 e D4), numa transação só: idempotência (chave escopada pela
 * rota com o path), lock do idModelo, origem (404), próxima versão (422 se esgotadas), templates informados conferidos
 * (422), templates ausentes copiados da origem em lote, modelo criado e resposta gravada. A origem não muda; os campos
 * não são copiados (são referenciados). Uma origem sem um dos templates gera um clone sem aquele template, salvo se o
 * corpo informar um.
 */
public class ClonarModeloService implements ClonarModeloUseCase {

    private final CriacaoIdempotente idempotencia;
    private final Modelos modelos;
    private final TemplatesEstruturais estruturais;
    private final TemplatesVariaveis variaveis;
    private final RepresentacaoCriacao<Modelo> representacao;

    public ClonarModeloService(Transacao transacao, ChavesIdempotencia chaves, Modelos modelos,
            TemplatesEstruturais estruturais, TemplatesVariaveis variaveis,
            RepresentacaoCriacao<Modelo> representacao) {
        this.idempotencia = new CriacaoIdempotente(transacao, chaves);
        this.modelos = modelos;
        this.estruturais = estruturais;
        this.variaveis = variaveis;
        this.representacao = representacao;
    }

    @Override
    public RespostaCriacao clonar(Comando comando) {
        var validacao = new Validacao();
        ChaveModelo origem = ChaveModelo.de(validacao, comando.idModelo(), comando.versao());
        // a rota leva o path: a mesma chave em outra origem é outra operação (o formato do path já foi validado acima)
        String rota = "POST /modelos/" + comando.idModelo() + "/versoes/" + comando.versao() + "/clones";
        var chave = validacao.valor("Idempotency-Key", () -> new ChaveIdempotencia(rota, comando.idempotencyKey()));
        var clonagem = ClonagemModelo.de(validacao, comando.descricao(), comando.idTemplateEstrutural(),
                comando.idTemplateVariavel());
        validacao.confirmar();
        return idempotencia.executar(chave, clonagem, () -> clonar(origem, clonagem));
    }

    private RespostaCriacao clonar(ChaveModelo origem, ClonagemModelo clonagem) {
        // o lock vale até o fim desta transação: origem, máximo e inserções ficam serializados por idModelo
        Integer maiorAtual = modelos.travarEObterMaiorVersao(origem.idModelo()).map(Versao::valor).orElse(null);
        Modelo base = modelos.buscar(origem).orElseThrow(
                () -> new RecursoNaoEncontradoException("Modelo " + origem + " não encontrado"));
        Versao nova = Versao.proxima(maiorAtual);
        // os templates informados são conferidos antes de qualquer cópia: nada é criado se algum não existe
        Referencias.conferirTemplates(estruturais, variaveis, clonagem.idTemplateEstrutural(),
                clonagem.idTemplateVariavel());

        IdTemplate estrutural = clonagem.idTemplateEstrutural() != null ? clonagem.idTemplateEstrutural()
                : copiarEstrutural(base.idTemplateEstrutural(), nova);
        IdTemplate variavel = clonagem.idTemplateVariavel() != null ? clonagem.idTemplateVariavel()
                : copiarVariavel(base.idTemplateVariavel(), nova);
        Descricao descricao = clonagem.descricao() != null ? clonagem.descricao() : base.descricao();
        Modelo criado = modelos.criar(new ChaveModelo(origem.idModelo(), nova),
                new NovoModelo(origem.idModelo(), descricao, estrutural, variavel));
        return representacao.representar(criado);
    }

    /** Template estrutural novo (RASCUNHO, nome com sufixo) com as associações da origem; nulo se a origem não tem. */
    private IdTemplate copiarEstrutural(IdTemplate origem, Versao nova) {
        if (origem == null) {
            return null;
        }
        // a FK garante que a origem existe; ausência aqui é defeito, não entrada do cliente
        TemplateEstrutural base = estruturais.buscar(origem).orElseThrow(
                () -> new IllegalStateException("template estrutural " + origem + " da origem não existe"));
        IdTemplate copia = estruturais.criar(new NovoTemplate(NomeCopia.de(base.nome(), nova), base.descricao()))
                .idTemplate();
        estruturais.copiarAssociacoes(origem, copia);
        return copia;
    }

    /** Template variável novo (RASCUNHO, nome com sufixo) com as associações da origem; nulo se a origem não tem. */
    private IdTemplate copiarVariavel(IdTemplate origem, Versao nova) {
        if (origem == null) {
            return null;
        }
        TemplateVariavel base = variaveis.buscar(origem).orElseThrow(
                () -> new IllegalStateException("template variável " + origem + " da origem não existe"));
        IdTemplate copia = variaveis.criar(new NovoTemplate(NomeCopia.de(base.nome(), nova), base.descricao()))
                .idTemplate();
        variaveis.copiarAssociacoes(origem, copia);
        return copia;
    }
}
