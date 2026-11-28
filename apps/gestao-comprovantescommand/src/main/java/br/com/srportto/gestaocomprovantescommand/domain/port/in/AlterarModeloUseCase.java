package br.com.srportto.gestaocomprovantescommand.domain.port.in;

import br.com.srportto.gestaocomprovantescommand.domain.model.Alteracao;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.Modelo;

/** PATCH /modelos/{idModelo}/versoes/{versao} (JSON Merge Patch, If-Match obrigatório). */
public interface AlterarModeloUseCase {

    Modelo alterar(Comando comando);

    /** {@code versaoEsperada}: versão do If-Match (a borda web responde 428 quando ele falta). */
    record Comando(String idModelo, Integer versao, long versaoEsperada, Alteracao<String> descricao,
            Alteracao<String> idTemplateEstrutural, Alteracao<String> idTemplateVariavel) {
    }
}
