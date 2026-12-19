package br.com.srportto.gestaocomprovantescommand.domain.model.comprovante;

import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Comprovante emitido e persistido. {@code dataHoraEmissao} é o instante gravado pelo banco no INSERT ({@code now()}),
 * devolvido pela porta de persistência. Comprovante é imutável: não há atualização nem exclusão (design D4).
 */
public record Comprovante(UUID idComprovante, ChaveModelo chave, Map<String, Object> valores,
        Map<String, String> indexadores, OffsetDateTime dataHoraEmissao) {

    public Comprovante {
        Objects.requireNonNull(idComprovante, "idComprovante");
        Objects.requireNonNull(chave, "chave");
        Objects.requireNonNull(dataHoraEmissao, "dataHoraEmissao");
        // null é forma de valor aceito (campo com aceitaNuloVazio = true): a cópia imutável preserva os nulos
        valores = Collections.unmodifiableMap(new LinkedHashMap<>(valores));
        // ordem das posições (1 a 5): a resposta da emissão e a consulta leem os indexadores nessa ordem
        indexadores = Collections.unmodifiableMap(new TreeMap<>(indexadores));
    }
}