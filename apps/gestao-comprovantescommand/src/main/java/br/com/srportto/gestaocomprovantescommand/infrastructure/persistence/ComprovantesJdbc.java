package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import br.com.srportto.gestaocomprovantescommand.domain.model.comprovante.Comprovante;
import br.com.srportto.gestaocomprovantescommand.domain.model.comprovante.NovoComprovante;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Comprovantes;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Adaptador JDBC de {@code comprovantes.comprovante} (design D8): a validação e o INSERT acontecem na mesma conexão,
 * já que o {@link JdbcClient} usa a conexão da transação JPA aberta pela porta {@code Transacao}.
 *
 * <p>A role de escrita não tem SELECT na tabela, então o PostgreSQL 18 recusaria {@code INSERT ... RETURNING}. O
 * adaptador lê os dois padrões do banco ANTES do INSERT, na mesma transação ({@code now()} é estável dentro dela,
 * então o lido é exatamente o que a coluna {@code data_hora_emissao DEFAULT now()} vai persistir):
 * {@code uuidv7()} para o identificador e {@code now()} para o instante de emissão. A aplicação nunca informa
 * {@code data_hora_emissao}: quem decide o instante é o banco.
 */
@Component
public class ComprovantesJdbc implements Comprovantes {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    ComprovantesJdbc(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public Comprovante gravar(NovoComprovante novo) {
        UUID id = jdbc.sql("SELECT uuidv7()").query(UUID.class).single();
        OffsetDateTime instante = jdbc.sql("SELECT now()").query(OffsetDateTime.class).single();
        // valores e indexadores vão como jsonb; indexadores tem posição como chave e valor sempre texto (design D3)
        jdbc.sql("INSERT INTO comprovantes.comprovante (id_comprovante, id_modelo, versao, valores, indexadores) "
                        + "VALUES (:id, :idModelo, :versao, CAST(:valores AS jsonb), CAST(:indexadores AS jsonb))")
                .param("id", id)
                .param("idModelo", novo.chave().idModelo().valor())
                .param("versao", novo.chave().versao().valor())
                .param("valores", json.writeValueAsString(novo.valores()))
                .param("indexadores", json.writeValueAsString(novo.indexadores()))
                .update();
        return new Comprovante(id, novo.chave(), novo.valores(), novo.indexadores(), instante);
    }
}