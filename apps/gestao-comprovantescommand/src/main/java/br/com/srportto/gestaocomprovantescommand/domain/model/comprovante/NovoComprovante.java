package br.com.srportto.gestaocomprovantescommand.domain.model.comprovante;

import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Comprovante a gravar: o par (idModelo, versao) de origem, os valores aceitos na forma de emissão (design D2) e os
 * indexadores desnormalizados na forma de texto (design D3), já calculados pela {@link ComposicaoModelo}.
 */
public record NovoComprovante(ChaveModelo chave, Map<String, Object> valores, Map<String, String> indexadores) {

    public NovoComprovante {
        Objects.requireNonNull(chave, "chave");
        // null é forma de valor aceito (campo com aceitaNuloVazio = true, contrato ValorComprovante):
        // Map.copyOf recusaria valor nulo, então a cópia imutável preserva as chaves com null
        valores = Collections.unmodifiableMap(new LinkedHashMap<>(valores));
        // TreeMap: ordem das posições, como em Comprovante (Map.copyOf não garante ordem)
        indexadores = Collections.unmodifiableMap(new TreeMap<>(indexadores));
    }
}