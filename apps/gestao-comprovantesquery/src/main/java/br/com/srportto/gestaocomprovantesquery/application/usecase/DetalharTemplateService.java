package br.com.srportto.gestaocomprovantesquery.application.usecase;

import br.com.srportto.gestaocomprovantesquery.domain.exception.TemplateNaoEncontradoException;
import br.com.srportto.gestaocomprovantesquery.domain.model.CampoEstrutural;
import br.com.srportto.gestaocomprovantesquery.domain.model.CampoVariavel;
import br.com.srportto.gestaocomprovantesquery.domain.model.IdTemplate;
import br.com.srportto.gestaocomprovantesquery.domain.model.TemplateDetalhe;
import br.com.srportto.gestaocomprovantesquery.domain.model.TipoTemplate;
import br.com.srportto.gestaocomprovantesquery.domain.port.in.DetalharTemplateUseCase;
import br.com.srportto.gestaocomprovantesquery.domain.port.out.CatalogoTemplates;

/** Caso de uso sem anotação de framework; o bean é declarado em {@code infrastructure/config}. */
public class DetalharTemplateService implements DetalharTemplateUseCase {

    private final CatalogoTemplates catalogo;

    public DetalharTemplateService(CatalogoTemplates catalogo) {
        this.catalogo = catalogo;
    }

    @Override
    public TemplateDetalhe<CampoEstrutural> detalharEstrutural(IdTemplate id) {
        return catalogo.buscarEstrutural(id)
                .orElseThrow(() -> new TemplateNaoEncontradoException(TipoTemplate.ESTRUTURAL, id));
    }

    @Override
    public TemplateDetalhe<CampoVariavel> detalharVariavel(IdTemplate id) {
        return catalogo.buscarVariavel(id)
                .orElseThrow(() -> new TemplateNaoEncontradoException(TipoTemplate.VARIAVEL, id));
    }
}
