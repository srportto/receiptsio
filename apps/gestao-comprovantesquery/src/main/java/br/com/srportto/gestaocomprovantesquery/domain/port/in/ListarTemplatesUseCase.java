package br.com.srportto.gestaocomprovantesquery.domain.port.in;

import br.com.srportto.gestaocomprovantesquery.domain.model.FiltroTemplates;
import br.com.srportto.gestaocomprovantesquery.domain.model.Pagina;
import br.com.srportto.gestaocomprovantesquery.domain.model.TemplateResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.TipoTemplate;

/** Porta de entrada: listagem de templates de um tipo, paginada e filtrável. */
public interface ListarTemplatesUseCase {

    Pagina<TemplateResumo> listar(TipoTemplate tipo, FiltroTemplates filtro);
}
