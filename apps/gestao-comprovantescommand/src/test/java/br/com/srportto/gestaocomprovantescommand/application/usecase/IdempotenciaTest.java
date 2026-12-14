package br.com.srportto.gestaocomprovantescommand.application.usecase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.domain.exception.CampoJaExisteException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ChaveIdempotenciaEmUsoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ChaveIdempotenciaReutilizadaException;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ChaveIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.HashCorpo;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.NovoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Nome;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.TipoDado;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.CriarCampoUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.CriarTemplateUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.CriarTemplateUseCase.Comando;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Idempotência das criações (design D6): replay, corpo diferente, escopo por rota e rollback da reserva. */
class IdempotenciaTest {

    PortasEmMemoria portas;
    CriarTemplateUseCase criarEstrutural;
    CriarTemplateUseCase criarVariavel;

    @BeforeEach
    void iniciar() {
        portas = new PortasEmMemoria();
        criarEstrutural = new CriarTemplateService<TemplateEstrutural>(CriarTemplateService.ROTA_ESTRUTURAL, portas.transacao,
                portas.chaves, portas.estruturais, portas.campos, d -> PortasEmMemoria.representar(d.template()));
        criarVariavel = new CriarTemplateService<TemplateVariavel>(CriarTemplateService.ROTA_VARIAVEL, portas.transacao,
                portas.chaves, portas.variaveis, portas.campos, d -> PortasEmMemoria.representar(d.template()));
    }

    @Test
    @DisplayName("Mesma chave e mesmo corpo: a mesma resposta (mesmo id) e um único template")
    void replay() {
        var primeira = criarEstrutural.criar(new Comando("chave-1", "Estrutura DOC v1", null));
        var repetida = criarEstrutural.criar(new Comando("chave-1", "Estrutura DOC v1", null));
        assertEquals(primeira, repetida);
        assertEquals(1, portas.estruturais.linhas.size());
    }

    @Test
    @DisplayName("A chave gravada guarda o SHA-256 do corpo canônico e a resposta")
    void chaveGravada() {
        var resposta = criarEstrutural.criar(new Comando("chave-1", "Estrutura DOC v1", null));
        var linha = portas.chaves.linhas.get(new ChaveIdempotencia(CriarTemplateService.ROTA_ESTRUTURAL, "chave-1"));
        assertEquals(HashCorpo.de(new NovoTemplate(new Nome("Estrutura DOC v1"), null)), linha.hashCorpo());
        assertEquals(resposta, linha.resposta());
    }

    @Test
    @DisplayName("Mesma chave com outro corpo: 422 e nada criado")
    void corpoDiferente() {
        criarEstrutural.criar(new Comando("chave-1", "Estrutura DOC v1", null));
        assertThrows(ChaveIdempotenciaReutilizadaException.class,
                () -> criarEstrutural.criar(new Comando("chave-1", "Estrutura DOC v2", null)));
        assertEquals(1, portas.estruturais.linhas.size());
    }

    @Test
    @DisplayName("A chave vale por rota: a mesma chave em outra rota cria outro recurso")
    void escopoPorRota() {
        var estrutural = criarEstrutural.criar(new Comando("chave-1", "Partes", null));
        var variavel = criarVariavel.criar(new Comando("chave-1", "Partes", null));
        assertNotEquals(estrutural.location(), variavel.location());
        assertEquals(1, portas.variaveis.linhas.size());
    }

    @Test
    @DisplayName("Erro de negócio desfaz a reserva: o retry com o corpo corrigido cria, sem 422")
    void erroDeNegocioNaoGravaChave() {
        portas.campos.semear("valor", TipoDado.DECIMAL);
        CriarCampoUseCase criarCampo = new CriarCampoService(portas.transacao, portas.chaves, portas.campos,
                PortasEmMemoria::representar);
        assertThrows(CampoJaExisteException.class,
                () -> criarCampo.criar(new CriarCampoUseCase.Comando("chave-1", "valor", "DECIMAL", null)));
        assertTrue(portas.chaves.linhas.isEmpty());
        assertEquals(1, portas.transacao.desfeitas);

        var resposta = criarCampo.criar(new CriarCampoUseCase.Comando("chave-1", "valor", "TEXTO", null));
        assertEquals(201, resposta.status());
    }

    @Test
    @DisplayName("Chave existente sem resposta gravada (criação em andamento): 409")
    void chaveEmUso() {
        String hash = HashCorpo.de(new NovoTemplate(new Nome("Estrutura DOC v1"), null));
        portas.chaves.linhas.put(new ChaveIdempotencia(CriarTemplateService.ROTA_ESTRUTURAL, "chave-1"),
                new PortasEmMemoria.Linha(hash, null));
        assertThrows(ChaveIdempotenciaEmUsoException.class,
                () -> criarEstrutural.criar(new Comando("chave-1", "Estrutura DOC v1", null)));
        assertTrue(portas.estruturais.linhas.isEmpty());
    }
}
