package br.com.srportto.gestaocomprovantescommand.domain.port.out;

import br.com.srportto.gestaocomprovantescommand.domain.model.template.NovoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.Template;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import java.util.Optional;

/**
 * Operações da criação de template comuns aos dois tipos (estrutural e variável). A criação com origem (design D3) usa
 * só estas: as tabelas e as entidades continuam separadas em cada porta específica.
 */
public interface Templates<T extends Template> {

    boolean existe(IdTemplate idTemplate);

    Optional<T> buscar(IdTemplate idTemplate);

    /** Grava em RASCUNHO, sem campos, com id UUIDv7 gerado na gravação. */
    T criar(NovoTemplate novo);

    /**
     * Copia todas as associações de {@code origem} para {@code destino} (template recém-criado) numa única instrução
     * em lote, sem tocar a raiz da origem. Mesmos campos, ordem, indexador, aceita nulo/vazio e descrição.
     */
    void copiarAssociacoes(IdTemplate origem, IdTemplate destino);
}
