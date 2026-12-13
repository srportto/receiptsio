package br.com.srportto.gestaocomprovantescommand.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.domain.model.template.NomeCopia;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Nome;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Versao;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Nome do template copiado no clone: sufixo {@code (cópia vN)} e truncamento para caber em 100 caracteres. */
class NomeCopiaTest {

    @Test
    @DisplayName("nome curto recebe o sufixo inteiro")
    void nomeCurto() {
        assertEquals("Estrutura PIX v2 (cópia v4)",
                NomeCopia.de(new Nome("Estrutura PIX v2"), new Versao(4)).valor());
    }

    @Test
    @DisplayName("nome de 100 caracteres com versão 4: total exatamente 100 e termina com o sufixo")
    void nomeDeCemCaracteres() {
        String origem = "a".repeat(100);

        String copia = NomeCopia.de(new Nome(origem), new Versao(4)).valor();

        assertEquals(100, copia.codePointCount(0, copia.length()));
        assertTrue(copia.endsWith(" (cópia v4)"));
        assertEquals("a".repeat(89) + " (cópia v4)", copia);
    }

    @Test
    @DisplayName("espaço sobrando no ponto de corte é removido antes do sufixo")
    void semEspacoSobrandoNoCorte() {
        String origem = "a".repeat(88) + " " + "b".repeat(10);

        String copia = NomeCopia.de(new Nome(origem), new Versao(4)).valor();

        assertEquals("a".repeat(88) + " (cópia v4)", copia);
        assertFalse(copia.contains("  "));
    }

    @Test
    @DisplayName("versão de 3 dígitos (v999) conta no total: 100 caracteres com o sufixo de 13")
    void versaoDeTresDigitos() {
        String copia = NomeCopia.de(new Nome("b".repeat(100)), new Versao(999)).valor();

        assertEquals(100, copia.codePointCount(0, copia.length()));
        assertEquals("b".repeat(87) + " (cópia v999)", copia);
    }

    @Test
    @DisplayName("o corte conta code points, não caracteres UTF-16 (emoji ocupa um code point)")
    void contaCodePoints() {
        String copia = NomeCopia.de(new Nome("😀".repeat(100)), new Versao(4)).valor();

        assertEquals(100, copia.codePointCount(0, copia.length()));
        assertTrue(copia.endsWith(" (cópia v4)"));
    }

    @Test
    @DisplayName("o resultado é sempre um Nome válido: não vazio e até 100 caracteres")
    void resultadoSempreValido() {
        for (int tamanho : new int[] {1, 50, 88, 89, 90, 100}) {
            String copia = NomeCopia.de(new Nome("c".repeat(tamanho)), new Versao(999)).valor();

            assertTrue(copia.codePointCount(0, copia.length()) <= Nome.MAXIMO_CARACTERES, "tamanho " + tamanho);
            assertFalse(copia.isBlank(), "tamanho " + tamanho);
        }
    }
}
