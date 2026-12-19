package br.com.srportto.gestaocomprovantesquery.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import br.com.srportto.gestaocomprovantesquery.application.usecase.ListarComprovantesService;
import br.com.srportto.gestaocomprovantesquery.domain.exception.ParametrosInvalidosException;
import br.com.srportto.gestaocomprovantesquery.domain.model.ComprovanteResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.ConsultaComprovantes;
import br.com.srportto.gestaocomprovantesquery.domain.model.ErroParametro;
import br.com.srportto.gestaocomprovantesquery.domain.model.PageRequest;
import br.com.srportto.gestaocomprovantesquery.domain.model.Pagina;
import br.com.srportto.gestaocomprovantesquery.domain.port.out.Comprovantes;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Listagem de comprovantes: o caso de uso repassa a consulta e a validação ocorre antes de tocar o banco. */
class ListarComprovantesTest {

    /** Porta simulada: registra o que recebeu e devolve o que foi preparado. */
    static class ComprovantesFalso implements Comprovantes {
        final List<ConsultaComprovantes> consultas = new ArrayList<>();
        Pagina<ComprovanteResumo> paginaPronta;

        @Override
        public Pagina<ComprovanteResumo> listar(ConsultaComprovantes consulta) {
            consultas.add(consulta);
            return paginaPronta;
        }
    }

    /** Sem parâmetros de consulta desconhecidos na maioria dos testes. */
    private static final List<String> SEM_DESCONHECIDOS = List.of();

    /** Sem parâmetros repetidos na maioria dos testes. */
    private static final List<String> SEM_REPETIDOS = List.of();

    @Test
    @DisplayName("Listar repassa a consulta à porta e devolve a página dela")
    void listarRepassaConsulta() {
        var comprovantes = new ComprovantesFalso();
        var item = new ComprovanteResumo(UUID.randomUUID(), "COMPPIX", 2,
                Map.of("1", "PIX-A1"), Map.of("valor", "150.00"), OffsetDateTime.now());
        comprovantes.paginaPronta = Pagina.de(List.of(item), new PageRequest(1, 20), 1);
        var consulta = ConsultaComprovantes.de("PIX-A1", null, null, null, null, null, null, SEM_DESCONHECIDOS, SEM_REPETIDOS);

        var pagina = new ListarComprovantesService(comprovantes).listar(consulta);

        assertSame(comprovantes.paginaPronta, pagina);
        assertEquals(List.of(consulta), comprovantes.consultas);
    }

    @Test
    @DisplayName("Filtros chegam à consulta na ordem das posições (1 a 5); a ausência em uma posição não restringe")
    void filtrosRepassadosPorPosicao() {
        var consulta = ConsultaComprovantes.de("A", null, "C", null, "E", null, "50", SEM_DESCONHECIDOS, SEM_REPETIDOS);

        assertEquals(Arrays.asList("A", null, "C", null, "E"), consulta.indexadores());
        assertEquals(new PageRequest(1, 50), consulta.pagina());
    }

    @Test
    @DisplayName("Sem filtro nenhum: todas as posições nulas e paginação padrão (page 1, size 20)")
    void ausenciaNaoRestringe() {
        var consulta = ConsultaComprovantes.de(null, null, null, null, null, null, null, SEM_DESCONHECIDOS, SEM_REPETIDOS);

        assertEquals(Arrays.asList(null, null, null, null, null), consulta.indexadores());
        assertEquals(new PageRequest(1, 20), consulta.pagina());
    }

    @Test
    @DisplayName("Filtro presente e vazio (ou só espaços) é erro da posição, não restrição vazia")
    void filtroVazioErro() {
        var erro = assertThrows(ParametrosInvalidosException.class,
                () -> ConsultaComprovantes.de("  ", null, "", null, "x", null, null, SEM_DESCONHECIDOS, SEM_REPETIDOS));

        assertEquals(List.of(new ErroParametro("indexador1", "não pode ser vazio"),
                new ErroParametro("indexador3", "não pode ser vazio")), erro.erros());
    }

    @Test
    @DisplayName("size fora de 1 a 100 e page menor que 1: erro com a faixa informada, antes do banco")
    void paginacaoInvalida() {
        var zero = assertThrows(ParametrosInvalidosException.class,
                () -> ConsultaComprovantes.de(null, null, null, null, null, null, "0", SEM_DESCONHECIDOS, SEM_REPETIDOS));
        assertEquals(List.of(new ErroParametro("size", "deve ser um inteiro de 1 a 100")), zero.erros());

        var acima = assertThrows(ParametrosInvalidosException.class,
                () -> ConsultaComprovantes.de(null, null, null, null, null, null, "101", SEM_DESCONHECIDOS, SEM_REPETIDOS));
        assertEquals(List.of(new ErroParametro("size", "deve ser um inteiro de 1 a 100")), acima.erros());

        var paginaZero = assertThrows(ParametrosInvalidosException.class,
                () -> ConsultaComprovantes.de(null, null, null, null, null, "0", null, SEM_DESCONHECIDOS, SEM_REPETIDOS));
        assertEquals(List.of(new ErroParametro("page", "deve ser um inteiro maior ou igual a 1")),
                paginaZero.erros());
    }

    @Test
    @DisplayName("Parâmetro de consulta desconhecido entra em errors[] junto com os demais erros")
    void parametroDesconhecidoAgregado() {
        var erro = assertThrows(ParametrosInvalidosException.class,
                () -> ConsultaComprovantes.de(null, null, null, null, null, null, "0", List.of("pagina"), SEM_REPETIDOS));

        assertEquals(List.of(new ErroParametro("pagina", "parâmetro de consulta desconhecido"),
                new ErroParametro("size", "deve ser um inteiro de 1 a 100")), erro.erros());
    }

    @Test
    @DisplayName("Filtro com caractere nulo (U+0000) é erro da posição: o Postgres não guarda esse caractere")
    void filtroComNulo() {
        var erro = assertThrows(ParametrosInvalidosException.class,
                () -> ConsultaComprovantes.de(null, "a\u0000b", null, null, null, null, null, SEM_DESCONHECIDOS,
                        SEM_REPETIDOS));

        assertEquals(List.of(new ErroParametro("indexador2", "não pode conter o caractere nulo")), erro.erros());
    }

    @Test
    @DisplayName("Filtro com quebra de linha e outros controles continua válido: a emissão também os aceita")
    void filtroComControleAceito() {
        var consulta = ConsultaComprovantes.de("linha1\nlinha2", null, "a\tb", null, null, null, null,
                SEM_DESCONHECIDOS, SEM_REPETIDOS);

        assertEquals(Arrays.asList("linha1\nlinha2", null, "a\tb", null, null), consulta.indexadores());
    }

    @Test
    @DisplayName("Parâmetro repetido: erro com o nome, e o valor juntado não gera erro de conteúdo a mais")
    void parametroRepetido() {
        // size=10&size=20 chega como "10,20": só o erro de repetição, não o de inteiro
        var erro = assertThrows(ParametrosInvalidosException.class,
                () -> ConsultaComprovantes.de(null, null, null, null, null, null, "10,20", SEM_DESCONHECIDOS,
                        List.of("size")));

        assertEquals(List.of(new ErroParametro("size", "não pode ser repetido")), erro.erros());
    }

    @Test
    @DisplayName("Parâmetro repetido acumula com os demais erros, na ordem: desconhecido, repetido, conteúdo")
    void parametroRepetidoAcumulado() {
        var erro = assertThrows(ParametrosInvalidosException.class,
                () -> ConsultaComprovantes.de(null, "a,b", null, null, null, null, "101", SEM_DESCONHECIDOS,
                        List.of("indexador2")));

        assertEquals(List.of(new ErroParametro("indexador2", "não pode ser repetido"),
                new ErroParametro("size", "deve ser um inteiro de 1 a 100")), erro.erros());
    }
}