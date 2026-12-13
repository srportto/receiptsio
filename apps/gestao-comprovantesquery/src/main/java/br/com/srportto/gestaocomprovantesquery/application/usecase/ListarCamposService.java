package br.com.srportto.gestaocomprovantesquery.application.usecase;

import br.com.srportto.gestaocomprovantesquery.domain.model.CampoResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.FiltroCampos;
import br.com.srportto.gestaocomprovantesquery.domain.model.Pagina;
import br.com.srportto.gestaocomprovantesquery.domain.port.in.ListarCamposUseCase;
import br.com.srportto.gestaocomprovantesquery.domain.port.out.CatalogoCampos;

/** Caso de uso sem anotação de framework; o bean é declarado em {@code infrastructure/config}. */
public class ListarCamposService implements ListarCamposUseCase {

    private final CatalogoCampos catalogo;

    public ListarCamposService(CatalogoCampos catalogo) {
        this.catalogo = catalogo;
    }

    @Override
    public Pagina<CampoResumo> listar(FiltroCampos filtro) {
        return catalogo.listar(filtro);
    }
}
