package br.com.srportto.gestaocomprovantescommand.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.com.srportto.gestaocomprovantescommand.domain.model.comprovante.Comprovante;
import br.com.srportto.gestaocomprovantescommand.domain.model.comprovante.NovoComprovante;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Versao;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Os indexadores saem na ordem das posições, qualquer que seja a ordem em que foram declarados (design D8). */
class ComprovanteIndexadoresTest {

    private static final ChaveModelo CHAVE = new ChaveModelo(new IdModelo("COMPPIX"), new Versao(2));

    /** Cinco indexadores declarados fora de ordem. */
    private static Map<String, String> foraDeOrdem() {
        var indexadores = new LinkedHashMap<String, String>();
        indexadores.put("3", "c");
        indexadores.put("1", "a");
        indexadores.put("5", "e");
        indexadores.put("2", "b");
        indexadores.put("4", "d");
        return indexadores;
    }

    @Test
    @DisplayName("Comprovante: indexadores declarados fora de ordem saem em ordem de posição 1 a 5")
    void comprovanteOrdenaIndexadores() {
        var comprovante = new Comprovante(UUID.randomUUID(), CHAVE, Map.of(), foraDeOrdem(),
                OffsetDateTime.parse("2026-12-19T14:30:05-03:00"));

        assertEquals(List.of("1", "2", "3", "4", "5"), List.copyOf(comprovante.indexadores().keySet()));
    }

    @Test
    @DisplayName("NovoComprovante: indexadores declarados fora de ordem saem em ordem de posição 1 a 5")
    void novoComprovanteOrdenaIndexadores() {
        var novo = new NovoComprovante(CHAVE, Map.of(), foraDeOrdem());

        assertEquals(List.of("1", "2", "3", "4", "5"), List.copyOf(novo.indexadores().keySet()));
    }
}
