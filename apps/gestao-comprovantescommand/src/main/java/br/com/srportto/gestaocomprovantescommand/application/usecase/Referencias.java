package br.com.srportto.gestaocomprovantescommand.application.usecase;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ReferenciaInexistenteException;
import br.com.srportto.gestaocomprovantescommand.domain.model.campo.Campo;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.Associacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.ErroValidacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Campos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesEstruturais;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesVariaveis;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Conferência de referências do corpo (422), apontando cada uma que não existe. */
final class Referencias {

    private Referencias() {
    }

    /** Templates informados no modelo (nulo = não informado). */
    static void conferirTemplates(TemplatesEstruturais estruturais, TemplatesVariaveis variaveis,
            IdTemplate idTemplateEstrutural, IdTemplate idTemplateVariavel) {
        var erros = new ArrayList<ErroValidacao>();
        if (idTemplateEstrutural != null && !estruturais.existe(idTemplateEstrutural)) {
            erros.add(new ErroValidacao("idTemplateEstrutural",
                    "template estrutural " + idTemplateEstrutural + " não existe"));
        }
        if (idTemplateVariavel != null && !variaveis.existe(idTemplateVariavel)) {
            erros.add(new ErroValidacao("idTemplateVariavel",
                    "template variável " + idTemplateVariavel + " não existe"));
        }
        if (!erros.isEmpty()) {
            throw new ReferenciaInexistenteException(erros);
        }
    }

    /**
     * Campos da lista final, numa consulta só; cada item com campo inexistente vira erro com o índice enviado pelo
     * cliente (a lista preserva a ordem de entrada). Devolve os campos encontrados, para montar a resposta.
     */
    static Map<IdCampo, Campo> conferirCampos(Campos campos, List<? extends Associacao> lista) {
        Map<IdCampo, Campo> encontrados = campos.buscarPorIds(
                lista.stream().map(Associacao::idCampo).collect(Collectors.toUnmodifiableSet()));
        var erros = new ArrayList<ErroValidacao>();
        for (int i = 0; i < lista.size(); i++) {
            IdCampo idCampo = lista.get(i).idCampo();
            if (!encontrados.containsKey(idCampo)) {
                erros.add(new ErroValidacao("campos[" + i + "].idCampo", "campo " + idCampo + " não existe"));
            }
        }
        if (!erros.isEmpty()) {
            throw new ReferenciaInexistenteException(erros);
        }
        return encontrados;
    }
}
