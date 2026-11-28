package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.BancoDeTeste;
import br.com.srportto.gestaocomprovantescommand.ClienteApi;
import br.com.srportto.gestaocomprovantescommand.infrastructure.persistence.Admin;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Teto do pool (D8): com o pool reduzido a 1 conexão e ela retida, a requisição seguinte espera no máximo o
 * {@code connection-timeout} e responde 503 com Retry-After, sem ficar pendurada; liberada a conexão, volta a 200.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.hikari.maximum-pool-size=1",
        "spring.datasource.hikari.connection-timeout=500"
})
class PoolEsgotadoApiTest {

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registro) {
        BancoDeTeste.registrar(registro);
    }

    @LocalServerPort
    int porta;

    @Autowired
    DataSource dataSource;

    @Test
    @DisplayName("Pool esgotado: 503 em até connection-timeout (+ folga), depois volta a 200")
    void poolEsgotado() throws SQLException {
        var api = new ClienteApi(porta);
        long idCampo = Admin.numero("SELECT min(id_campo) FROM catalogo.campo");
        long ms;
        try (var retida = dataSource.getConnection()) {
            assertTrue(retida.isValid(1));
            long inicio = System.nanoTime();
            var resposta = api.get("/campos/" + idCampo).status(503).semDetalhesInternos();
            ms = (System.nanoTime() - inicio) / 1_000_000;
            assertEquals(ApiExceptionHandler.TENTAR_EM_SEGUNDOS, resposta.cabecalho("Retry-After"));
        }
        System.out.println("PoolEsgotadoApiTest: 503 em " + ms + " ms (connection-timeout = 500 ms)");
        assertTrue(ms >= 450, "esperou menos que o connection-timeout: " + ms + " ms");
        assertTrue(ms < 3_000, "deveria responder logo após o connection-timeout: " + ms + " ms");
        api.get("/campos/" + idCampo).status(200);
    }
}
