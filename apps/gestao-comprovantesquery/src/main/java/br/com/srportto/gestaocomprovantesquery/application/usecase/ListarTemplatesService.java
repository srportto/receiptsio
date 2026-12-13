package br.com.srportto.gestaocomprovantesquery.application.usecase;

import br.com.srportto.gestaocomprovantesquery.domain.model.FiltroTemplates;
import br.com.srportto.gestaocomprovantesquery.domain.model.Pagina;
import br.com.srportto.gestaocomprovantesquery.domain.model.TemplateResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.TipoTemplate;
import br.com.srportto.gestaocomprovantesquery.domain.port.in.ListarTemplatesUseCase;
import br.com.srportto.gestaocomprovantesquery.domain.port.out.CatalogoTemplates;

/** Caso de uso sem anotação de framework; o bean é declarado em {@code infrastructure/config}. */
public class ListarTemplatesService implements ListarTemplatesUseCase {

    private final CatalogoTemplates catalogo;

    public ListarTemplatesService(CatalogoTemplates catalogo) {
        this.catalogo = catalogo;
    }

    @Override
    public Pagina<TemplateResumo> listar(TipoTemplate tipo, FiltroTemplates filtro) {
        return catalogo.listar(tipo, filtro);
    }
}
