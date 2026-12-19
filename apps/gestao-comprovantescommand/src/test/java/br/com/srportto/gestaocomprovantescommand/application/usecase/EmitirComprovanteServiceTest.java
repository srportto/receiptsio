package br.com.srportto.gestaocomprovantescommand.application.usecase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ChaveIdempotenciaEmUsoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ChaveIdempotenciaReutilizadaException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.EntradaInvalidaException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ModeloAmbiguoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ModeloNaoAtivoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.RecursoNaoEncontradoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ChaveIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.HashCorpo;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Ordem;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.PosicaoIndexador;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.TipoDado;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.EmitirComprovanteUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.EmitirComprovanteUseCase.Comando;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Pré-condições do modelo (4.3) e a idempotência da emissão (5.1): 404 para modelo inexistente, 409 para situação
 * diferente de ATIVO, replay com um único comprovante, 422 para corpo diferente e rollback da reserva em erro de
 * negócio. As portas em memória restauram as tabelas no rollback, como o banco.
 */
class EmitirComprovanteServiceTest {

    private static final String UUID_EXEMPLO = "019ac9a0-7b7e-7000-8000-1b4f8b3a1c2d";

    PortasEmMemoria portas;
    EmitirComprovanteUseCase emitir;

    @BeforeEach
    void iniciar() {
        portas = new PortasEmMemoria();
        var idTransacao = portas.campos.semear("id_transacao", TipoDado.UUID);
        var chavePix = portas.campos.semear("chave_pix_recebedor", TipoDado.TEXTO);
        var valor = portas.campos.semear("valor", TipoDado.DECIMAL);
        var numeroLote = portas.campos.semear("numero_lote", TipoDado.INTEIRO);
        var estrutural = portas.estruturais.semear(SituacaoTemplate.PUBLICADO, List.of(
                new AssociacaoEstrutural(idTransacao.idCampo(), new Ordem(1), false, new PosicaoIndexador(1), null),
                new AssociacaoEstrutural(chavePix.idCampo(), new Ordem(2), false, null, null),
                new AssociacaoEstrutural(valor.idCampo(), new Ordem(3), false, new PosicaoIndexador(3), null)));
        var variavel = portas.variaveis.semear(SituacaoTemplate.PUBLICADO, List.of(
                new AssociacaoVariavel(numeroLote.idCampo(), new Ordem(1), true, null)));
        portas.modelos.semear("COMPPIX", 2, SituacaoModelo.ATIVO, estrutural.idTemplate(), variavel.idTemplate(), 0);
        emitir = new EmitirComprovanteService(portas.transacao, portas.chaves, portas.modelos, portas.estruturais,
                portas.variaveis, portas.campos, portas.comprovantes, PortasEmMemoria::representar);
    }

    private static Comando comando(String chave, Map<String, Object> valores) {
        return new Comando(chave, "COMPPIX", 2, valores);
    }

    private static Map<String, Object> valores(Object... chavesEValores) {
        var mapa = new LinkedHashMap<String, Object>();
        for (int i = 0; i < chavesEValores.length; i += 2) {
            mapa.put((String) chavesEValores[i], chavesEValores[i + 1]);
        }
        return mapa;
    }

    private static Map<String, Object> valoresValidos() {
        return valores("id_transacao", UUID_EXEMPLO, "chave_pix_recebedor", "contato@exemplo.com.br",
                "valor", "12.34");
    }

    @Test
    @DisplayName("Modelo inexistente: 404 e a reserva da chave é desfeita")
    void modeloInexistente() {
        var erro = assertThrows(RecursoNaoEncontradoException.class,
                () -> emitir.emitir(new Comando("chave-1", "COMPPIX", 999, valoresValidos())));
        assertEquals("Não existe o modelo COMPPIX versão 999.", erro.getMessage());
        assertTrue(portas.chaves.linhas.isEmpty());
        assertEquals(1, portas.transacao.desfeitas);
    }

    @Test
    @DisplayName("Modelo RASCUNHO: 409 e nada gravado")
    void rascunhoNaoEmite() {
        var estrutural = portas.estruturais.linhas.values().iterator().next();
        var variavel = portas.variaveis.linhas.values().iterator().next();
        portas.modelos.semear("COMPBOL", 1, SituacaoModelo.RASCUNHO, estrutural.idTemplate(), variavel.idTemplate(), 0);
        var erro = assertThrows(ModeloNaoAtivoException.class,
                () -> emitir.emitir(new Comando("chave-1", "COMPBOL", 1, valoresValidos())));
        assertEquals("O modelo COMPBOL versão 1 não está ATIVO e não pode emitir comprovante.", erro.getMessage());
        assertTrue(portas.chaves.linhas.isEmpty());
        assertTrue(portas.comprovantes.linhas.isEmpty());
        assertEquals(1, portas.transacao.desfeitas);
    }

    @Test
    @DisplayName("Versão INATIVO com outra ATIVO: 409")
    void inativoComOutraAtiva() {
        var estrutural = portas.estruturais.linhas.values().iterator().next();
        var variavel = portas.variaveis.linhas.values().iterator().next();
        portas.modelos.semear("COMPPIX", 1, SituacaoModelo.INATIVO, estrutural.idTemplate(), variavel.idTemplate(), 0);
        var erro = assertThrows(ModeloNaoAtivoException.class,
                () -> emitir.emitir(new Comando("chave-1", "COMPPIX", 1, valoresValidos())));
        assertEquals("O modelo COMPPIX versão 1 não está ATIVO e não pode emitir comprovante.", erro.getMessage());
        assertTrue(portas.comprovantes.linhas.isEmpty());
    }

    @Test
    @DisplayName("Emissão válida: 201 com um comprovante e indexadores na forma de texto (D3)")
    void emiteComIndexadores() {
        var resposta = emitir.emitir(comando("chave-1", valoresValidos()));
        assertEquals(201, resposta.status());
        assertTrue(resposta.location().startsWith("/comprovantes/"));
        assertEquals(1, portas.comprovantes.linhas.size());
        var gravado = portas.comprovantes.linhas.values().iterator().next();
        assertEquals(Map.of("1", UUID_EXEMPLO, "3", "12.34"), gravado.indexadores());
        assertEquals("COMPPIX", gravado.chave().idModelo().valor());
        assertEquals(2, gravado.chave().versao().valor());
        assertEquals(PortasEmMemoria.AGORA, gravado.dataHoraEmissao());
    }

    @Test
    @DisplayName("Mesma chave e mesmo corpo: a mesma resposta e um único comprovante")
    void replay() {
        var primeira = emitir.emitir(comando("chave-1", valoresValidos()));
        var repetida = emitir.emitir(comando("chave-1", valoresValidos()));
        assertEquals(primeira, repetida);
        assertEquals(1, portas.comprovantes.linhas.size());
    }

    @Test
    @DisplayName("Mesma chave com corpo diferente: 422 e um único comprovante")
    void corpoDiferente() {
        emitir.emitir(comando("chave-1", valoresValidos()));
        assertThrows(ChaveIdempotenciaReutilizadaException.class,
                () -> emitir.emitir(comando("chave-1",
                        valores("id_transacao", UUID_EXEMPLO, "chave_pix_recebedor", "outro@exemplo.com.br",
                                "valor", "12.34"))));
        assertEquals(1, portas.comprovantes.linhas.size());
    }

    @Test
    @DisplayName("Chave inválida: 400 apontando Idempotency-Key, sem abrir transação")
    void chaveInvalida() {
        var erro = assertThrows(EntradaInvalidaException.class,
                () -> emitir.emitir(comando("chave inválida!", valoresValidos())));
        assertEquals(List.of("Idempotency-Key"), erro.erros().stream().map(e -> e.parametro()).toList());
        assertTrue(portas.chaves.linhas.isEmpty());
        assertEquals(0, portas.transacao.iniciadas);
    }

    @Test
    @DisplayName("Valores inválidos: 400 com todos os erros juntos e a reserva desfeita")
    void valoresInvalidos() {
        var erro = assertThrows(EntradaInvalidaException.class,
                () -> emitir.emitir(comando("chave-1",
                        valores("id_transacao", "   ", "campo_inexistente", 1, "valor", "12.34"))));
        // primeiro o campo desconhecido, depois a ordem da composição: indexador em branco e obrigatório ausente
        assertEquals(List.of("valores.campo_inexistente", "valores.id_transacao", "valores.chave_pix_recebedor"),
                erro.erros().stream().map(e -> e.parametro()).toList());
        assertTrue(portas.chaves.linhas.isEmpty());
        assertTrue(portas.comprovantes.linhas.isEmpty());
        assertEquals(1, portas.transacao.desfeitas);
    }

    @Test
    @DisplayName("Chave existente sem resposta gravada (emissão em andamento): 409")
    void chaveEmUso() {
        var comando = comando("chave-1", valoresValidos());
        portas.chaves.linhas.put(new ChaveIdempotencia(EmitirComprovanteService.ROTA, "chave-1"),
                new PortasEmMemoria.Linha(HashCorpo.de(comando), null));
        assertThrows(ChaveIdempotenciaEmUsoException.class, () -> emitir.emitir(comando));
        assertTrue(portas.comprovantes.linhas.isEmpty());
    }

    @Test
    @DisplayName("Modelo ATIVO com nome ambíguo (codigo TEXTO e codigo INTEIRO): 409 nomeando o campo, nada gravado e a reserva desfeita")
    void modeloAmbiguo() {
        var codigoTexto = portas.campos.semear("codigo", TipoDado.TEXTO);
        var codigoInteiro = portas.campos.semear("codigo", TipoDado.INTEIRO);
        var estrutural = portas.estruturais.semear(SituacaoTemplate.PUBLICADO, List.of(
                new AssociacaoEstrutural(codigoTexto.idCampo(), new Ordem(1), false, new PosicaoIndexador(1), null)));
        var variavel = portas.variaveis.semear(SituacaoTemplate.PUBLICADO, List.of(
                new AssociacaoVariavel(codigoInteiro.idCampo(), new Ordem(1), true, null)));
        portas.modelos.semear("COMPAMB", 1, SituacaoModelo.ATIVO, estrutural.idTemplate(), variavel.idTemplate(), 0);

        var erro = assertThrows(ModeloAmbiguoException.class,
                () -> emitir.emitir(new Comando("chave-1", "COMPAMB", 1, valores("codigo", "abc"))));

        assertEquals("O modelo COMPAMB versão 1 tem campos diferentes com o mesmo nome (codigo) e não pode emitir "
                + "comprovante.", erro.getMessage());
        assertTrue(portas.chaves.linhas.isEmpty());
        assertTrue(portas.comprovantes.linhas.isEmpty());
        assertEquals(1, portas.transacao.desfeitas);
    }

    @Test
    @DisplayName("Mesmo campo nos dois templates (COMPPIX v2 do seed): a emissão continua aceita (201)")
    void mesmoCampoNosDoisTemplatesEmite() {
        var campo = portas.campos.semear("data_hora_transacao", TipoDado.DATA_HORA);
        var estrutural = portas.estruturais.semear(SituacaoTemplate.PUBLICADO, List.of(
                new AssociacaoEstrutural(campo.idCampo(), new Ordem(1), false, new PosicaoIndexador(1), null)));
        var variavel = portas.variaveis.semear(SituacaoTemplate.PUBLICADO, List.of(
                new AssociacaoVariavel(campo.idCampo(), new Ordem(1), false, null)));
        portas.modelos.semear("COMPMSC", 1, SituacaoModelo.ATIVO, estrutural.idTemplate(), variavel.idTemplate(), 0);

        var resposta = emitir.emitir(new Comando("chave-1", "COMPMSC", 1,
                valores("data_hora_transacao", "2026-12-19T10:30:00-03:00")));

        assertEquals(201, resposta.status());
    }
}