package br.com.srportto.gestaocomprovantescommand.domain.port.in;

import br.com.srportto.gestaocomprovantescommand.domain.model.campo.Campo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.Modelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.DetalheTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;

/** GETs dos recursos editáveis (com a versão de controle, base do ETag). Recurso ausente: 404. */
public interface ConsultarRecursoEditavelUseCase {

    Campo campo(Long idCampo);

    Modelo modelo(String idModelo, Integer versao);

    DetalheTemplate<TemplateEstrutural> templateEstrutural(String idTemplate);

    DetalheTemplate<TemplateVariavel> templateVariavel(String idTemplate);
}
