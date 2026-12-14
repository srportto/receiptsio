package br.com.srportto.gestaocomprovantescommand.domain.port.in;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;

/**
 * POST /modelos/{idModelo}/versoes/{versao}/clones (idempotente, chave escopada pela rota com o path): cria em
 * RASCUNHO a próxima versão do idModelo a partir da origem. Para cada tipo de template, o informado é referenciado e o
 * ausente é copiado da origem. A origem não muda.
 */
public interface ClonarModeloUseCase {

    RespostaCriacao clonar(Comando comando);

    /**
     * {@code versao} e {@code idModelo} vêm do path já lidos; os demais campos são do corpo, opcionais ({@code null} =
     * ausente).
     */
    record Comando(String idempotencyKey, String idModelo, Integer versao, String descricao,
            String idTemplateEstrutural, String idTemplateVariavel) {

        /** Clone sem templates informados: os dois são copiados da origem. */
        public Comando(String idempotencyKey, String idModelo, Integer versao, String descricao) {
            this(idempotencyKey, idModelo, versao, descricao, null, null);
        }
    }
}
