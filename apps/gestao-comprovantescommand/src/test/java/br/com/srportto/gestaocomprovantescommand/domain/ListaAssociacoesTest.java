package br.com.srportto.gestaocomprovantescommand.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.domain.exception.EntradaInvalidaException;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.EntradaAssociacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.ListaAssociacoes;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.ErroValidacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Validação da lista final do PUT de campos, antes do banco (design D5). */
class ListaAssociacoesTest {

    static EntradaAssociacao item(long idCampo, int ordem, boolean aceitaNulo, Integer indexador) {
        return new EntradaAssociacao(idCampo, ordem, aceitaNulo, indexador, null);
    }

    @Test
    @DisplayName("Lista válida: preserva a ordem de entrada (para o 422 apontar o índice enviado)")
    void listaValida() {
        var lista = ListaAssociacoes.estrutural(new Validacao(),
                List.of(item(3, 2, false, null), item(1, 1, false, 1), item(13, 3, true, null)));
        assertEquals(List.of(3L, 1L, 13L), lista.stream().map(a -> a.idCampo().valor()).toList());
        assertEquals(1, lista.get(1).posicaoIndexador().valor());
    }

    @Test
    @DisplayName("Lista vazia é aceita (template sem campos)")
    void listaVazia() {
        assertEquals(List.of(), ListaAssociacoes.variavel(new Validacao(), List.of()));
    }

    @Test
    @DisplayName("Ordem repetida aponta todos os itens envolvidos")
    void ordemRepetida() {
        assertEquals(List.of("campos[0].ordem", "campos[2].ordem"), parametrosEstrutural(
                List.of(item(1, 3, false, null), item(2, 1, false, null), item(5, 3, false, null))));
    }

    @Test
    @DisplayName("Campo repetido aponta os dois itens")
    void campoRepetido() {
        assertEquals(List.of("campos[0].idCampo", "campos[1].idCampo"),
                parametrosEstrutural(List.of(item(7, 1, false, null), item(7, 2, false, null))));
    }

    @Test
    @DisplayName("Indexador repetido é erro; indexador nulo pode repetir")
    void indexadorRepetido() {
        assertEquals(List.of("campos[0].posicaoIndexador", "campos[1].posicaoIndexador"),
                parametrosEstrutural(List.of(item(1, 1, false, 2), item(2, 2, false, 2), item(3, 3, true, null),
                        item(4, 4, true, null))));
    }

    @Test
    @DisplayName("Indexador que aceita nulo ou vazio é recusado")
    void indexadorAceitandoNulo() {
        assertEquals(List.of("campos[0].aceitaNuloVazio"),
                parametrosEstrutural(List.of(item(1, 1, true, 1))));
    }

    @Test
    @DisplayName("Indexador fora de 1..5 na lista aponta o item")
    void indexadorForaDoLimite() {
        assertEquals(List.of("campos[0].posicaoIndexador", "campos[1].posicaoIndexador"),
                parametrosEstrutural(List.of(item(1, 1, false, 0), item(2, 2, false, 6))));
    }

    @Test
    @DisplayName("Template variável não aceita indexador")
    void indexadorNoVariavel() {
        assertEquals(List.of("campos[1].posicaoIndexador"),
                parametros(ListaAssociacoes::variavel, List.of(item(1, 1, false, null), item(2, 2, false, 1))));
    }

    @Test
    @DisplayName("Obrigatórios ausentes no item: todos os erros juntos")
    void obrigatoriosAusentes() {
        assertEquals(List.of("campos[0].idCampo", "campos[0].ordem", "campos[0].aceitaNuloVazio"),
                parametrosEstrutural(List.of(new EntradaAssociacao(null, null, null, null, null))));
    }

    @Test
    @DisplayName("Descrição no template acima de 1000 caracteres aponta o item")
    void descricaoLonga() {
        assertEquals(List.of("campos[0].descricaoCampoTemplate"), parametrosEstrutural(
                List.of(new EntradaAssociacao(1L, 1, false, null, "d".repeat(1001)))));
    }

    @Test
    @DisplayName("200 itens aceitos; 201 recusados com um erro só, na lista")
    void teto() {
        assertEquals(200, ListaAssociacoes.estrutural(new Validacao(), itens(200)).size());
        assertEquals(List.of("campos"), parametrosEstrutural(itens(201)));
    }

    @Test
    @DisplayName("Lista ausente é obrigatória")
    void listaAusente() {
        var erros = new ArrayList<String>();
        var validacao = new Validacao();
        ListaAssociacoes.estrutural(validacao, null);
        validacao.erros().forEach(e -> erros.add(e.parametro()));
        assertTrue(erros.contains("campos"));
    }

    private static List<EntradaAssociacao> itens(int quantidade) {
        return IntStream.rangeClosed(1, quantidade).mapToObj(i -> item(i, i, true, null)).toList();
    }

    private static List<String> parametrosEstrutural(List<EntradaAssociacao> itens) {
        return parametros(ListaAssociacoes::estrutural, itens);
    }

    private static List<String> parametros(BiFunction<Validacao, List<EntradaAssociacao>, ?> validar,
            List<EntradaAssociacao> itens) {
        var validacao = new Validacao();
        validar.apply(validacao, itens);
        var erro = assertThrows(EntradaInvalidaException.class, validacao::confirmar);
        return erro.erros().stream().map(ErroValidacao::parametro).toList();
    }
}
