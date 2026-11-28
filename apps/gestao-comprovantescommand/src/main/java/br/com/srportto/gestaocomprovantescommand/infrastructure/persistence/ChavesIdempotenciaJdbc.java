package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ChaveIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ReservaChave;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.ChavesIdempotencia;
import java.time.Duration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Adaptador JDBC de {@code catalogo.chave_idempotencia} (design D6). O {@link JdbcClient} usa a mesma conexão da
 * transação JPA aberta pela porta {@code Transacao}: reserva, criação do recurso e resposta confirmam juntas.
 *
 * <p>{@code corpo_resposta} guarda um envelope {@code {"etag": ..., "corpo": "<texto>"}}: o ETag não tem coluna
 * própria e o corpo fica como texto JSON para o replay devolver os mesmos bytes (o JSONB reordenaria as chaves).
 */
@Component
public class ChavesIdempotenciaJdbc implements ChavesIdempotencia {

    private final JdbcClient jdbc;

    ChavesIdempotenciaJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public ReservaChave reservar(ChaveIdempotencia chave, String hashCorpo) {
        // com a mesma chave em voo noutra transação, o INSERT espera pela PK até ela confirmar (limite: lock_timeout)
        int inseridas = jdbc.sql("INSERT INTO catalogo.chave_idempotencia (rota, chave, hash_corpo) "
                        + "VALUES (:rota, :chave, :hash) ON CONFLICT (rota, chave) DO NOTHING")
                .param("rota", chave.rota())
                .param("chave", chave.valor())
                .param("hash", hashCorpo)
                .update();
        if (inseridas == 1) {
            return new ReservaChave.Nova();
        }
        return jdbc.sql("SELECT hash_corpo, status_http, location, corpo_resposta ->> 'etag' AS etag, "
                        + "corpo_resposta ->> 'corpo' AS corpo FROM catalogo.chave_idempotencia "
                        + "WHERE rota = :rota AND chave = :chave")
                .param("rota", chave.rota())
                .param("chave", chave.valor())
                .query((linha, numero) -> new ReservaChave.Existente(linha.getString("hash_corpo"),
                        linha.getObject("status_http") == null ? null
                                : new RespostaCriacao(linha.getInt("status_http"), linha.getString("location"),
                                        linha.getString("etag"), linha.getString("corpo"))))
                .single();
    }

    @Override
    public void gravarResposta(ChaveIdempotencia chave, RespostaCriacao resposta) {
        jdbc.sql("UPDATE catalogo.chave_idempotencia SET status_http = :status, location = :location, "
                        + "corpo_resposta = jsonb_build_object('etag', CAST(:etag AS text), 'corpo', CAST(:corpo AS text)) "
                        + "WHERE rota = :rota AND chave = :chave")
                .param("status", resposta.status())
                .param("location", resposta.location())
                .param("etag", resposta.etag())
                .param("corpo", resposta.corpo())
                .param("rota", chave.rota())
                .param("chave", chave.valor())
                .update();
    }

    /**
     * Apaga chaves mais antigas que a retenção, em lotes (cada DELETE é a sua própria transação, curta). Várias
     * réplicas podem rodar ao mesmo tempo: apagar em dobro é inofensivo. Devolve o total apagado.
     */
    public int expurgar(Duration retencao, int tamanhoLote) {
        int total = 0;
        int apagadas;
        do {
            apagadas = jdbc.sql("DELETE FROM catalogo.chave_idempotencia WHERE (rota, chave) IN ("
                            + "SELECT rota, chave FROM catalogo.chave_idempotencia "
                            + "WHERE data_hora_criacao < now() - make_interval(secs => :segundos) LIMIT :lote)")
                    .param("segundos", (double) retencao.toSeconds())
                    .param("lote", tamanhoLote)
                    .update();
            total += apagadas;
        } while (apagadas == tamanhoLote);
        return total;
    }
}
