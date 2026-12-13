package br.com.srportto.gestaocomprovantescommand.domain;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.domain.exception.EntradaInvalidaException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.PrecondicaoNaoAtendidaException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ValorInvalidoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.campo.NovoCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ChaveIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.NovoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.ErroValidacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Nome;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Ordem;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.PosicaoIndexador;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.TipoDado;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Versao;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Invariantes dos tipos de valor nos limites, e o acúmulo de todos os erros de uma requisição. */
class TiposDeValorTest {

    @ParameterizedTest(name = "versão {0} recusada")
    @ValueSource(ints = {0, 1000, -1})
    void versaoForaDe1a999(int valor) {
        assertThrows(ValorInvalidoException.class, () -> new Versao(valor));
    }

    @ParameterizedTest(name = "versão {0} aceita")
    @ValueSource(ints = {1, 999})
    void versaoNosLimites(int valor) {
        assertEquals(valor, new Versao(valor).valor());
    }

    @ParameterizedTest(name = "indexador {0} recusado")
    @ValueSource(ints = {0, 6})
    void indexadorForaDe1a5(int valor) {
        assertThrows(ValorInvalidoException.class, () -> new PosicaoIndexador(valor));
    }

    @ParameterizedTest(name = "indexador {0} aceito")
    @ValueSource(ints = {1, 5})
    void indexadorNosLimites(int valor) {
        assertDoesNotThrow(() -> new PosicaoIndexador(valor));
    }

    @Test
    @DisplayName("Ordem e idCampo começam em 1; nulo é obrigatório")
    void ordemEIdCampo() {
        assertThrows(ValorInvalidoException.class, () -> new Ordem(0));
        assertDoesNotThrow(() -> new Ordem(1));
        assertThrows(ValorInvalidoException.class, () -> new IdCampo(0));
        assertThrows(ValorInvalidoException.class, () -> Ordem.de(null));
    }

    @Test
    @DisplayName("Nome: 100 caracteres aceito, 101 recusado, em branco e nulo recusados; conta code points")
    void nome() {
        assertDoesNotThrow(() -> new Nome("a".repeat(100)));
        assertThrows(ValorInvalidoException.class, () -> new Nome("a".repeat(101)));
        assertThrows(ValorInvalidoException.class, () -> new Nome("   "));
        assertThrows(ValorInvalidoException.class, () -> new Nome(""));
        assertThrows(ValorInvalidoException.class, () -> new Nome(null));
        // 100 emojis = 200 unidades UTF-16, mas 100 caracteres para o VARCHAR(100)
        assertDoesNotThrow(() -> new Nome("😀".repeat(100)));
    }

    @Test
    @DisplayName("Descrição: 1000 aceita, 1001 recusada; a obrigatória (modelo) recusa em branco")
    void descricao() {
        assertDoesNotThrow(() -> new Descricao("d".repeat(1000)));
        assertThrows(ValorInvalidoException.class, () -> new Descricao("d".repeat(1001)));
        assertThrows(ValorInvalidoException.class, () -> Descricao.obrigatoria("  "));
        assertThrows(ValorInvalidoException.class, () -> Descricao.obrigatoria("d".repeat(1001)));
    }

    @ParameterizedTest(name = "idModelo \"{0}\" recusado")
    @ValueSource(strings = {"comp pix", "", "ABCDEFGHIJK", "COMP-PIX", "comppix"})
    void idModeloInvalido(String valor) {
        assertThrows(ValorInvalidoException.class, () -> new IdModelo(valor));
    }

    @Test
    @DisplayName("idModelo de 1 e de 10 caracteres aceitos")
    void idModeloValido() {
        assertDoesNotThrow(() -> new IdModelo("A"));
        assertDoesNotThrow(() -> new IdModelo("COMP_PIX10"));
    }

    @ParameterizedTest(name = "tipo \"{0}\" fora do domínio")
    @ValueSource(strings = {"MOEDA", "texto", ""})
    void tipoForaDoDominio(String valor) {
        var erro = assertThrows(ValorInvalidoException.class, () -> TipoDado.de(valor));
        assertTrue(erro.getMessage().contains("DATA_HORA"), erro.getMessage());
    }

    @Test
    @DisplayName("Os sete tipos do contrato são aceitos")
    void tiposDoDominio() {
        for (String tipo : List.of("TEXTO", "INTEIRO", "DECIMAL", "DATA", "DATA_HORA", "BOOLEANO", "UUID")) {
            assertEquals(tipo, TipoDado.de(tipo).name());
        }
    }

    @Test
    @DisplayName("IdTemplate só na forma canônica de UUID")
    void idTemplate() {
        assertDoesNotThrow(() -> IdTemplate.de("019ab5c0-1a2b-7c3d-8e4f-000000000301"));
        assertThrows(ValorInvalidoException.class, () -> IdTemplate.de("1-1-1-1-1"));
        assertThrows(ValorInvalidoException.class, () -> IdTemplate.de("nao-e-uuid"));
    }

    @Test
    @DisplayName("Idempotency-Key: 1 a 64 caracteres em [A-Za-z0-9_-]")
    void chaveIdempotencia() {
        assertDoesNotThrow(() -> new ChaveIdempotencia("POST /campos", "k".repeat(64)));
        assertThrows(ValorInvalidoException.class, () -> new ChaveIdempotencia("POST /campos", "k".repeat(65)));
        assertThrows(ValorInvalidoException.class, () -> new ChaveIdempotencia("POST /campos", "a b"));
        assertThrows(ValorInvalidoException.class, () -> new ChaveIdempotencia("POST /campos", ""));
    }

    @Test
    @DisplayName("Só RASCUNHO é editável, no modelo e no template")
    void situacoes() {
        assertTrue(SituacaoModelo.RASCUNHO.editavel());
        assertFalse(SituacaoModelo.ATIVO.editavel());
        assertFalse(SituacaoModelo.INATIVO.editavel());
        assertTrue(SituacaoTemplate.RASCUNHO.editavel());
        assertFalse(SituacaoTemplate.PUBLICADO.editavel());
    }

    @Test
    @DisplayName("idModelo \"comp pix\" recusado na criação de modelo: erro em idModelo (a versão não é entrada)")
    void variosErrosDoModelo() {
        assertEquals(List.of("idModelo"),
                parametros(v -> NovoModelo.de(v, "comp pix", "Comprovante", null, null)));
    }

    @Test
    @DisplayName("Vários erros juntos no campo: nome em branco, tipo fora do domínio e descrição longa")
    void variosErrosDoCampo() {
        assertEquals(List.of("nomeCampo", "tipoDado", "descricaoBase"),
                parametros(v -> NovoCampo.de(v, " ", "MOEDA", "d".repeat(1001))));
    }

    private static List<String> parametros(Consumer<Validacao> validar) {
        var validacao = new Validacao();
        validar.accept(validacao);
        var erro = assertThrows(EntradaInvalidaException.class, validacao::confirmar);
        return erro.erros().stream().map(ErroValidacao::parametro).toList();
    }

    @Test
    @DisplayName("próxima versão de um modelo sem versões é 1")
    void proximaSemVersoes() {
        assertEquals(1, Versao.proxima(null).valor());
    }

    @Test
    @DisplayName("próxima versão é a maior mais 1")
    void proximaSoma() {
        assertEquals(4, Versao.proxima(3).valor());
        assertEquals(999, Versao.proxima(998).valor());
    }

    @Test
    @DisplayName("com 999 versões a próxima passa do teto: 422 com erro em versao")
    void proximaPassaDoTeto() {
        var erro = assertThrows(PrecondicaoNaoAtendidaException.class, () -> Versao.proxima(999));

        assertEquals(List.of(new ErroValidacao("versao", "o modelo já tem 999 versões")), erro.erros());
    }
}
