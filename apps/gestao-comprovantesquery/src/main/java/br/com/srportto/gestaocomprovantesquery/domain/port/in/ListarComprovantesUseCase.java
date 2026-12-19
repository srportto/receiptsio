package br.com.srportto.gestaocomprovantesquery.domain.port.in;

import br.com.srportto.gestaocomprovantesquery.domain.model.ComprovanteResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.ConsultaComprovantes;
import br.com.srportto.gestaocomprovantesquery.domain.model.Pagina;

/** Porta de entrada: listagem paginada dos comprovantes emitidos, com filtros por posição de indexador. */
public interface ListarComprovantesUseCase {

    Pagina<ComprovanteResumo> listar(ConsultaComprovantes consulta);
}