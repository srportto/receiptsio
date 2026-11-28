package br.com.srportto.gestaocomprovantescommand.domain.model.template;

import br.com.srportto.gestaocomprovantescommand.domain.model.campo.Campo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import java.util.Map;

/**
 * Template com os campos que ele referencia (nome, tipo e descrição base), para montar a resposta: as associações
 * guardam só o id do campo.
 */
public record DetalheTemplate<T>(T template, Map<IdCampo, Campo> campos) {

    public DetalheTemplate {
        campos = Map.copyOf(campos);
    }
}
