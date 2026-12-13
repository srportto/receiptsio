package br.com.srportto.gestaocomprovantesquery.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import br.com.srportto.gestaocomprovantesquery.domain.exception.ParametrosInvalidosException;
import br.com.srportto.gestaocomprovantesquery.domain.model.ErroParametro;
import br.com.srportto.gestaocomprovantesquery.domain.model.FiltroCampos;
import br.com.srportto.gestaocomprovantesquery.domain.model.FiltroTemplates;
import br.com.srportto.gestaocomprovantesquery.domain.model.IdTemplate;
import br.com.srportto.gestaocomprovantesquery.domain.model.SituacaoTemplate;
import br.com.srportto.gestaocomprovantesquery.domain.model.TipoDado;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Filtros das listagens de campos e templates: padrões, domínio fechado e acúmulo de todos os erros. */
class FiltrosCatalogoTest {

    private static final String NOME_101 = "a".repeat(101);

    private static List<String> parametrosComErro(ParametrosInvalidosException erro) {
        return erro.erros().stream().map(ErroParametro::parametro).toList();
    }

    // ------------------------------------------------------------------ campos

    @Test
    @DisplayName("Campos sem parâmetro: sem filtros, página 1 e tamanho 20")
    void camposPadroes() {
        var filtro = FiltroCampos.de(null, null, null, null);
        assertNull(filtro.nome());
        assertNull(filtro.tipoDado());
        assertEquals(1, filtro.pagina().page());
        assertEquals(20, filtro.pagina().size());
    }

    @Test
    @DisplayName("Campos com valores válidos: nome como veio e tipoDado convertido")
    void camposValidos() {
        var filtro = FiltroCampos.de("PIX", "DECIMAL", "2", "100");
        assertEquals("PIX", filtro.nome());
        assertEquals(TipoDado.DECIMAL, filtro.tipoDado());
        assertEquals(2, filtro.pagina().page());
        assertEquals(100, filtro.pagina().size());
    }

    @Test
    @DisplayName("Nome com exatamente 100 caracteres e curingas é aceito como texto literal")
    void nomeNoLimite() {
        assertEquals(100, FiltroCampos.de("a".repeat(100), null, null, null).nome().length());
        assertEquals("%_", FiltroCampos.de("%_", null, null, null).nome());
    }

    @ParameterizedTest
    @ValueSource(strings = {"MOEDA", "decimal", "Texto"})
    @DisplayName("tipoDado fora do domínio (inclusive minúsculo) é rejeitado")
    void tipoDadoDesconhecido(String tipo) {
        var erro = assertThrows(ParametrosInvalidosException.class, () -> FiltroCampos.de(null, tipo, null, null));
        assertEquals(List.of("tipoDado"), parametrosComErro(erro));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    @DisplayName("nome presente e vazio (ou só espaços) é rejeitado: ausente é que não filtra")
    void nomeVazio(String nome) {
        var erro = assertThrows(ParametrosInvalidosException.class, () -> FiltroCampos.de(nome, null, null, null));
        assertEquals(List.of("nome"), parametrosComErro(erro));
        var erroTemplate = assertThrows(ParametrosInvalidosException.class,
                () -> FiltroTemplates.de(null, nome, null, null));
        assertEquals(List.of("nome"), parametrosComErro(erroTemplate));
    }

    @ParameterizedTest
    @ValueSource(strings = {"a\u0000b", "\t", "linha\nnova"})
    @DisplayName("nome com caractere de controle é rejeitado (o Postgres recusa NUL no ILIKE)")
    void nomeComControle(String nome) {
        var erro = assertThrows(ParametrosInvalidosException.class, () -> FiltroCampos.de(nome, null, null, null));
        assertEquals(List.of("nome"), parametrosComErro(erro));
        var erroTemplate = assertThrows(ParametrosInvalidosException.class,
                () -> FiltroTemplates.de(null, nome, null, null));
        assertEquals(List.of("nome"), parametrosComErro(erroTemplate));
    }

    @Test
    @DisplayName("nome com mais de 100 caracteres é rejeitado")
    void nomeLongo() {
        var erro = assertThrows(ParametrosInvalidosException.class, () -> FiltroCampos.de(NOME_101, null, null, null));
        assertEquals(List.of("nome"), parametrosComErro(erro));
    }

    @Test
    @DisplayName("Campos: todos os erros vêm juntos, na ordem dos parâmetros")
    void camposVariosErros() {
        var erro = assertThrows(ParametrosInvalidosException.class,
                () -> FiltroCampos.de(NOME_101, "MOEDA", "0", "500"));
        assertEquals(List.of("nome", "tipoDado", "page", "size"), parametrosComErro(erro));
    }

    // --------------------------------------------------------------- templates

    @Test
    @DisplayName("Templates sem parâmetro: sem filtros, página 1 e tamanho 20")
    void templatesPadroes() {
        var filtro = FiltroTemplates.de(null, null, null, null);
        assertNull(filtro.situacao());
        assertNull(filtro.nome());
        assertEquals(1, filtro.pagina().page());
    }

    @Test
    @DisplayName("Templates com valores válidos")
    void templatesValidos() {
        var filtro = FiltroTemplates.de("RASCUNHO", "pix", null, "5");
        assertEquals(SituacaoTemplate.RASCUNHO, filtro.situacao());
        assertEquals("pix", filtro.nome());
        assertEquals(5, filtro.pagina().size());
        assertEquals(SituacaoTemplate.PUBLICADO, FiltroTemplates.de("PUBLICADO", null, null, null).situacao());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ATIVO", "INATIVO", "rascunho", "XYZ"})
    @DisplayName("situacao de template fora de RASCUNHO/PUBLICADO (inclusive situação de modelo) é rejeitada")
    void situacaoDeModelo(String situacao) {
        var erro = assertThrows(ParametrosInvalidosException.class,
                () -> FiltroTemplates.de(situacao, null, null, null));
        assertEquals(List.of("situacao"), parametrosComErro(erro));
    }

    @Test
    @DisplayName("Templates: todos os erros vêm juntos, na ordem dos parâmetros")
    void templatesVariosErros() {
        var erro = assertThrows(ParametrosInvalidosException.class,
                () -> FiltroTemplates.de("ATIVO", NOME_101, "x", "0"));
        assertEquals(List.of("situacao", "nome", "page", "size"), parametrosComErro(erro));
    }

    // -------------------------------------------------------------- id no path

    @Test
    @DisplayName("idTemplate em UUID é aceito")
    void idTemplateValido() {
        var id = "0190a1b2-0000-7000-8000-000000000011";
        assertEquals(UUID.fromString(id), IdTemplate.de(id).valor());
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "", " ", "0190a1b2-0000-7000-8000-00000000001", "1-1-1-1-1",
            "0190a1b2-0000-7000-8000-0000000000111"})
    @DisplayName("idTemplate que não é UUID canônico é rejeitado")
    void idTemplateInvalido(String id) {
        var erro = assertThrows(ParametrosInvalidosException.class, () -> IdTemplate.de(id));
        assertEquals(List.of("idTemplate"), parametrosComErro(erro));
    }
}
