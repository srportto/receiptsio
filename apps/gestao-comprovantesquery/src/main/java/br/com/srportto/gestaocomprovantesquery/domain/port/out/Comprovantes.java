package br.com.srportto.gestaocomprovantesquery.domain.port.out;

import br.com.srportto.gestaocomprovantesquery.domain.model.ComprovanteResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.ConsultaComprovantes;
import br.com.srportto.gestaocomprovantesquery.domain.model.Pagina;

/** Porta de saída: leitura dos comprovantes emitidos (schema {@code comprovantes}). Só consulta. */
public interface Comprovantes {

    Pagina<ComprovanteResumo> listar(ConsultaComprovantes consulta);
}