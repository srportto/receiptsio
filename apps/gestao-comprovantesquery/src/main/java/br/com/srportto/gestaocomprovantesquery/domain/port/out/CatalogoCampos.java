package br.com.srportto.gestaocomprovantesquery.domain.port.out;

import br.com.srportto.gestaocomprovantesquery.domain.model.CampoResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.FiltroCampos;
import br.com.srportto.gestaocomprovantesquery.domain.model.Pagina;

/** Porta de saída: leitura do catálogo global de campos. */
public interface CatalogoCampos {

    Pagina<CampoResumo> listar(FiltroCampos filtro);
}
