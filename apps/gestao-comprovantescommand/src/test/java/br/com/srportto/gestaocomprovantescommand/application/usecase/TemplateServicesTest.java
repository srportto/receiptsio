package br.com.srportto.gestaocomprovantescommand.application.usecase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.domain.exception.RecursoNaoEncontradoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.TemplatePublicadoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.VersaoDesatualizadaException;
import br.com.srportto.gestaocomprovantescommand.domain.model.Alteracao;
import br.com.srportto.gestaocomprovantescommand.domain.model.campo.Campo;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.EntradaAssociacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Ordem;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.PosicaoIndexador;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.TipoDado;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.AlterarTemplateEstruturalUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.CriarTemplateUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.SubstituirCamposTemplateUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.SubstituirCamposTemplateUseCase.Comando;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Criar, alterar e correlacionar campos de templates: RASCUNHO, publicado (409), 412, 404, 422 e diferença. */
class TemplateServicesTest {

    PortasEmMemoria portas;
    CriarTemplateUseCase criarEstrutural;
    AlterarTemplateEstruturalUseCase alterarEstrutural;
    SubstituirCamposTemplateUseCase<TemplateEstrutural> camposEstrutural;
    SubstituirCamposTemplateUseCase<TemplateVariavel> camposVariavel;
    Campo idTransacao;
    Campo dataHora;
    Campo valor;

    @BeforeEach
    void iniciar() {
        portas = new PortasEmMemoria();
        idTransacao = portas.campos.semear("id_transacao", TipoDado.UUID);
        dataHora = portas.campos.semear("data_hora_transacao", TipoDado.DATA_HORA);
        valor = portas.campos.semear("valor", TipoDado.DECIMAL);
        criarEstrutural = new CriarTemplateService<TemplateEstrutural>(CriarTemplateService.ROTA_ESTRUTURAL, portas.transacao,
                portas.chaves, portas.estruturais, portas.campos, d -> PortasEmMemoria.representar(d.template()));
        alterarEstrutural = new AlterarTemplateEstruturalService(portas.transacao, portas.estruturais, portas.campos,
                PortasEmMemoria.RELOGIO);
        camposEstrutural = new SubstituirCamposTemplateEstruturalService(portas.transacao, portas.estruturais,
                portas.campos, PortasEmMemoria.RELOGIO);
        camposVariavel = new SubstituirCamposTemplateVariavelService(portas.transacao, portas.variaveis,
                portas.campos, PortasEmMemoria.RELOGIO);
    }

    private static EntradaAssociacao item(Campo campo, int ordem, Integer indexador) {
        return new EntradaAssociacao(campo.idCampo().valor(), ordem, false, indexador, null);
    }

    private static AssociacaoEstrutural associacao(Campo campo, int ordem, Integer indexador) {
        return new AssociacaoEstrutural(campo.idCampo(), new Ordem(ordem), false,
                indexador == null ? null : new PosicaoIndexador(indexador), null);
    }

    // ---------------------------------------------------------------- criar e alterar

    @Test
    @DisplayName("Criar template: RASCUNHO, sem campos, descrição nula; nome em branco é 400")
    void criar() {
        var resposta = criarEstrutural.criar(new CriarTemplateUseCase.Comando("k1", "Estrutura DOC v1", null));
        assertEquals(201, resposta.status());
        TemplateEstrutural criado = portas.estruturais.linhas.values().iterator().next();
        assertEquals(SituacaoTemplate.RASCUNHO, criado.situacao());
        assertTrue(criado.campos().isEmpty());
        assertNull(criado.descricao());
        assertEquals(List.of("nome"),
                Erros.de400(() -> criarEstrutural.criar(new CriarTemplateUseCase.Comando("k2", "   ", null))));
    }

    @Test
    @DisplayName("Renomear rascunho: novo nome, versão sobe, detalhe traz os campos do template")
    void renomearRascunho() {
        var template = portas.estruturais.semear(SituacaoTemplate.RASCUNHO, List.of(associacao(valor, 1, null)));
        var detalhe = alterarEstrutural.alterar(new AlterarTemplateEstruturalUseCase.Comando(
                template.idTemplate().toString(), 3, Alteracao.define("Estrutura PIX v3b"), Alteracao.mantem()));
        assertEquals("Estrutura PIX v3b", detalhe.template().nome().valor());
        assertEquals(4, detalhe.template().versaoControle());
        assertEquals(PortasEmMemoria.AGORA, detalhe.template().dataHoraAtualizacao());
        assertEquals(valor, detalhe.campos().get(valor.idCampo()));
    }

    @Test
    @DisplayName("Renomear publicado: 409 e o nome não muda")
    void renomearPublicado() {
        var template = portas.estruturais.semear(SituacaoTemplate.PUBLICADO, List.of());
        assertThrows(TemplatePublicadoException.class, () -> alterarEstrutural.alterar(
                new AlterarTemplateEstruturalUseCase.Comando(template.idTemplate().toString(), 3,
                        Alteracao.define("x"), Alteracao.mantem())));
        assertEquals(template, portas.estruturais.linhas.get(template.idTemplate()));
    }

    @Test
    @DisplayName("Alterar com ETag antigo: 412; template inexistente: 404; id malformado: 400")
    void alterarRecusas() {
        var template = portas.estruturais.semear(SituacaoTemplate.RASCUNHO, List.of());
        assertThrows(VersaoDesatualizadaException.class, () -> alterarEstrutural.alterar(
                new AlterarTemplateEstruturalUseCase.Comando(template.idTemplate().toString(), 2,
                        Alteracao.define("x"), Alteracao.mantem())));
        assertThrows(RecursoNaoEncontradoException.class, () -> alterarEstrutural.alterar(
                new AlterarTemplateEstruturalUseCase.Comando(UUID.randomUUID().toString(), 0,
                        Alteracao.define("x"), Alteracao.mantem())));
        assertEquals(List.of("idTemplate"), Erros.de400(() -> alterarEstrutural.alterar(
                new AlterarTemplateEstruturalUseCase.Comando("1-1-1-1-1", 0, Alteracao.define("x"),
                        Alteracao.mantem()))));
    }

    // ---------------------------------------------------------------- substituir associações

    @Test
    @DisplayName("Incluir três campos num template vazio: campos em ordem crescente e versão nova")
    void incluirCampos() {
        var template = portas.estruturais.semear(SituacaoTemplate.RASCUNHO, List.of());
        var detalhe = camposEstrutural.substituir(new Comando(template.idTemplate().toString(), 3,
                List.of(item(valor, 3, null), item(idTransacao, 1, 1), item(dataHora, 2, null))));
        assertEquals(List.of(idTransacao.idCampo(), dataHora.idCampo(), valor.idCampo()),
                detalhe.template().campos().stream().map(AssociacaoEstrutural::idCampo).toList());
        assertEquals(4, detalhe.template().versaoControle());
        assertEquals(3, detalhe.campos().size());
        assertEquals(3, portas.estruturais.ultimaDiferenca.incluir().size());
    }

    @Test
    @DisplayName("Trocar ordens e indexadores: a lista final reflete a troca; diferença com duas alterações")
    void trocarOrdemEIndexadores() {
        var template = portas.estruturais.semear(SituacaoTemplate.RASCUNHO,
                List.of(associacao(idTransacao, 1, 1), associacao(dataHora, 2, 2)));
        var detalhe = camposEstrutural.substituir(new Comando(template.idTemplate().toString(), 3,
                List.of(item(idTransacao, 2, 2), item(dataHora, 1, 1))));
        var primeiro = detalhe.template().campos().getFirst();
        assertEquals(dataHora.idCampo(), primeiro.idCampo());
        assertEquals(1, primeiro.posicaoIndexador().valor());
        assertEquals(2, portas.estruturais.ultimaDiferenca.alterar().size());
    }

    @Test
    @DisplayName("Retirar campo: ele deixa de compor o template")
    void retirarCampo() {
        var template = portas.estruturais.semear(SituacaoTemplate.RASCUNHO,
                List.of(associacao(idTransacao, 1, 1), associacao(valor, 2, null)));
        var detalhe = camposEstrutural.substituir(new Comando(template.idTemplate().toString(), 3,
                List.of(item(idTransacao, 1, 1))));
        assertEquals(List.of(idTransacao.idCampo()),
                detalhe.template().campos().stream().map(AssociacaoEstrutural::idCampo).toList());
        assertEquals(List.of(valor.idCampo()), portas.estruturais.ultimaDiferenca.remover());
    }

    @Test
    @DisplayName("Campo inexistente: 422 apontando o item e nenhuma associação muda")
    void campoInexistente() {
        var template = portas.estruturais.semear(SituacaoTemplate.RASCUNHO, List.of(associacao(valor, 1, null)));
        var inexistente = new EntradaAssociacao(999L, 2, true, null, null);
        assertEquals(List.of("campos[1].idCampo"), Erros.de422(() -> camposEstrutural.substituir(
                new Comando(template.idTemplate().toString(), 3, List.of(item(valor, 1, null), inexistente)))));
        assertEquals(template, portas.estruturais.linhas.get(template.idTemplate()));
    }

    @Test
    @DisplayName("Ordem repetida: 400 apontando os itens, sem abrir transação")
    void ordemRepetida() {
        var template = portas.estruturais.semear(SituacaoTemplate.RASCUNHO, List.of());
        assertEquals(List.of("campos[0].ordem", "campos[1].ordem"), Erros.de400(() -> camposEstrutural.substituir(
                new Comando(template.idTemplate().toString(), 3, List.of(item(valor, 3, null),
                        item(dataHora, 3, null))))));
        assertEquals(0, portas.transacao.iniciadas);
    }

    @Test
    @DisplayName("Substituir com ETag antigo: 412")
    void substituirVersaoAntiga() {
        var template = portas.estruturais.semear(SituacaoTemplate.RASCUNHO, List.of());
        assertThrows(VersaoDesatualizadaException.class, () -> camposEstrutural.substituir(
                new Comando(template.idTemplate().toString(), 1, List.of())));
    }

    @Test
    @DisplayName("Template variável publicado: 409 e nada muda")
    void variavelPublicado() {
        var template = portas.variaveis.semear(SituacaoTemplate.PUBLICADO, List.of());
        assertThrows(TemplatePublicadoException.class, () -> camposVariavel.substituir(
                new Comando(template.idTemplate().toString(), 1, List.of(item(valor, 1, null)))));
        assertEquals(template, portas.variaveis.linhas.get(template.idTemplate()));
    }

    @Test
    @DisplayName("Indexador no template variável: 400 apontando o item")
    void indexadorNoVariavel() {
        var template = portas.variaveis.semear(SituacaoTemplate.RASCUNHO, List.of());
        assertEquals(List.of("campos[0].posicaoIndexador"), Erros.de400(() -> camposVariavel.substituir(
                new Comando(template.idTemplate().toString(), 1, List.of(item(valor, 1, 1))))));
    }

    @Test
    @DisplayName("O mesmo campo no template estrutural e no variável: as duas operações são aceitas")
    void mesmoCampoNosDoisTemplates() {
        var estrutural = portas.estruturais.semear(SituacaoTemplate.RASCUNHO, List.of());
        var variavel = portas.variaveis.semear(SituacaoTemplate.RASCUNHO, List.of());
        camposEstrutural.substituir(new Comando(estrutural.idTemplate().toString(), 3,
                List.of(item(dataHora, 1, null))));
        var detalhe = camposVariavel.substituir(new Comando(variavel.idTemplate().toString(), 1,
                List.of(item(dataHora, 1, null))));
        assertEquals(new IdCampo(dataHora.idCampo().valor()), detalhe.template().campos().getFirst().idCampo());
        assertEquals(2, detalhe.template().versaoControle());
    }
}
