package br.com.srportto.gestaocomprovantesquery.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Escape dos metacaracteres do LIKE/ILIKE: o texto do usuário tem de chegar ao SQL como literal. */
class EscaparLikeTest {

    @Test
    @DisplayName("% e _ ganham barra invertida")
    void percentEUnderline() {
        assertEquals("\\%", LeituraCatalogo.escaparLike("%"));
        assertEquals("\\_", LeituraCatalogo.escaparLike("_"));
    }

    @Test
    @DisplayName("barra invertida é escapada por ela mesma")
    void barraInvertida() {
        assertEquals("\\\\", LeituraCatalogo.escaparLike("\\"));
    }

    @Test
    @DisplayName("combinados: a barra do usuário vai antes dos escapes acrescentados")
    void combinados() {
        assertEquals("a\\\\\\_\\%", LeituraCatalogo.escaparLike("a\\_%"));
    }

    @Test
    @DisplayName("texto sem especiais fica inalterado")
    void semEspeciais() {
        assertEquals("pix recebedor 2", LeituraCatalogo.escaparLike("pix recebedor 2"));
    }
}
