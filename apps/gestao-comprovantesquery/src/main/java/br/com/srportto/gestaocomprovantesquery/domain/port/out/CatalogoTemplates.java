package br.com.srportto.gestaocomprovantesquery.domain.port.out;

import br.com.srportto.gestaocomprovantesquery.domain.model.CampoEstrutural;
import br.com.srportto.gestaocomprovantesquery.domain.model.CampoVariavel;
import br.com.srportto.gestaocomprovantesquery.domain.model.FiltroTemplates;
import br.com.srportto.gestaocomprovantesquery.domain.model.IdTemplate;
import br.com.srportto.gestaocomprovantesquery.domain.model.Pagina;
import br.com.srportto.gestaocomprovantesquery.domain.model.TemplateDetalhe;
import br.com.srportto.gestaocomprovantesquery.domain.model.TemplateResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.TipoTemplate;
import java.util.Optional;

/** Porta de saída: leitura dos templates. Um id de outro tipo não é encontrado (vazio). */
public interface CatalogoTemplates {

    Pagina<TemplateResumo> listar(TipoTemplate tipo, FiltroTemplates filtro);

    Optional<TemplateDetalhe<CampoEstrutural>> buscarEstrutural(IdTemplate id);

    Optional<TemplateDetalhe<CampoVariavel>> buscarVariavel(IdTemplate id);
}
