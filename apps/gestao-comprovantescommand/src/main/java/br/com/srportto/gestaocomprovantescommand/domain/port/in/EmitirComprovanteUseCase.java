package br.com.srportto.gestaocomprovantescommand.domain.port.in;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.CorpoCanonico;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;
import java.util.Map;

/** Emissão de comprovante a partir de um modelo ATIVO (POST /comprovantes), com idempotência pela chave do cabeçalho. */
public interface EmitirComprovanteUseCase {

    RespostaCriacao emitir(Comando comando);

    /**
     * Comando de emissão. A forma canônica para o hash de idempotência é {@code idModelo}, {@code versao} e o mapa
     * {@code valores} (chaves ordenadas): mesma chave com o mesmo corpo reproduz a resposta original.
     */
    record Comando(String idempotencyKey, String idModelo, Integer versao, Map<String, Object> valores)
            implements CorpoCanonico {

        @Override
        public String canonico() {
            return CorpoCanonico.objeto("idModelo", idModelo, "versao", versao, "valores", valores);
        }
    }
}