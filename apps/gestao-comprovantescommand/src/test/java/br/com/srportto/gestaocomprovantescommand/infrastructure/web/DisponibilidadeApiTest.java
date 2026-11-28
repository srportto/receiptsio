package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.com.srportto.gestaocomprovantescommand.BancoDeTeste;
import br.com.srportto.gestaocomprovantescommand.ClienteApi;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Aplicação de pé contra o banco real: smoke test, probes e a configuração efetiva da conexão (role, pool e limites
 * de sessão do design D8), lida da própria sessão aberta pelo pool da aplicação.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DisponibilidadeApiTest {

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registro) {
        BancoDeTeste.registrar(registro);
    }

    @LocalServerPort
    int porta;

    @Autowired
    DataSource dataSource;

    ClienteApi api;

    @BeforeEach
    void iniciar() {
        api = new ClienteApi(porta);
    }

    @Test
    @DisplayName("GET /disponibilidade devolve 200 com o nome da aplicação")
    void disponibilidade() {
        var json = api.get("/disponibilidade").status(200).json();
        assertEquals("gestao-comprovantescommand", json.get("aplicacao").asString());
        assertEquals("DISPONIVEL", json.get("status").asString());
    }

    @Test
    @DisplayName("Probes de liveness e readiness 200; grupo dependencias mostra o banco UP")
    void probes() {
        api.get("/actuator/health/liveness").status(200);
        api.get("/actuator/health/readiness").status(200);
        assertEquals("UP", api.get("/actuator/health/dependencias").status(200).json().get("status").asString());
    }

    @Test
    @DisplayName("Sessão da aplicação: role catalogo_escrita, statement_timeout 5 s, lock_timeout 2 s")
    void sessaoComLimites() throws SQLException {
        try (var conexao = dataSource.getConnection(); var st = conexao.createStatement();
                var rs = st.executeQuery("SELECT current_user, current_setting('statement_timeout'),"
                        + " current_setting('lock_timeout')")) {
            rs.next();
            assertEquals("catalogo_escrita", rs.getString(1));
            assertEquals("5s", rs.getString(2));
            assertEquals("2s", rs.getString(3));
        }
    }

    @Test
    @DisplayName("Pool Hikari: no máximo 5 conexões e espera de 2 s")
    void pool() {
        var hikari = (HikariDataSource) dataSource;
        assertEquals(5, hikari.getMaximumPoolSize());
        assertEquals(2000, hikari.getConnectionTimeout());
    }
}
