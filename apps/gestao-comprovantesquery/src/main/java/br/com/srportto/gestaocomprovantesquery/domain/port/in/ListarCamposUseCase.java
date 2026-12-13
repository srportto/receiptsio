package br.com.srportto.gestaocomprovantesquery.domain.port.in;

import br.com.srportto.gestaocomprovantesquery.domain.model.CampoResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.FiltroCampos;
import br.com.srportto.gestaocomprovantesquery.domain.model.Pagina;

/** Porta de entrada: listagem de campos, paginada e filtrável. */
public interface ListarCamposUseCase {

    Pagina<CampoResumo> listar(FiltroCampos filtro);
}
