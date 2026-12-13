package br.com.srportto.gestaocomprovantesquery.domain.port.in;

import br.com.srportto.gestaocomprovantesquery.domain.model.CampoEstrutural;
import br.com.srportto.gestaocomprovantesquery.domain.model.CampoVariavel;
import br.com.srportto.gestaocomprovantesquery.domain.model.IdTemplate;
import br.com.srportto.gestaocomprovantesquery.domain.model.TemplateDetalhe;

/** Porta de entrada: detalhe de um template com campos e modelos que o usam. */
public interface DetalharTemplateUseCase {

    /** Lança TemplateNaoEncontradoException se não houver template estrutural com o id. */
    TemplateDetalhe<CampoEstrutural> detalharEstrutural(IdTemplate id);

    /** Lança TemplateNaoEncontradoException se não houver template variável com o id. */
    TemplateDetalhe<CampoVariavel> detalharVariavel(IdTemplate id);
}
