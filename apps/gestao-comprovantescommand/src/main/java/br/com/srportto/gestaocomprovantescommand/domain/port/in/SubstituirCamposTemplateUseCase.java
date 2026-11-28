package br.com.srportto.gestaocomprovantescommand.domain.port.in;

import br.com.srportto.gestaocomprovantescommand.domain.model.template.DetalheTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.EntradaAssociacao;
import java.util.List;

/**
 * PUT /templates-estruturais/{id}/campos e PUT /templates-variaveis/{id}/campos: substitui a lista inteira de
 * associações (If-Match obrigatório). {@code T} é o tipo do template; há um bean por tipo.
 */
public interface SubstituirCamposTemplateUseCase<T> {

    DetalheTemplate<T> substituir(Comando comando);

    record Comando(String idTemplate, long versaoEsperada, List<EntradaAssociacao> campos) {
    }
}
