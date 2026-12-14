package br.com.srportto.gestaocomprovantescommand.domain.model.template;

import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import java.util.Set;

/**
 * O que é comum aos dois tipos de template e a criação com cópia precisa: o id e os campos que as associações
 * referenciam (para montar a resposta com nome e tipo de cada um).
 */
public interface Template {

    IdTemplate idTemplate();

    Set<IdCampo> idsCampos();
}
