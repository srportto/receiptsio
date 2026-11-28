package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

import br.com.srportto.gestaocomprovantescommand.BancoDeTeste;
import br.com.srportto.gestaocomprovantescommand.ClienteApi;
import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.PortBinding;
import com.github.dockerjava.api.model.Ports;
import java.io.IOException;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;

/**
 * Banco parado (D11): com o banco no ar a escrita dá 201; o banco cai e a escrita vira 503 com Retry-After; o banco
 * volta e, dentro do prazo, a escrita volta a 201 com o mesmo contexto Spring (sem reiniciar a aplicação).
 *
 * <p>Contêiner PRÓPRIO com porta do host fixada: {@code stop/start} sortearia outra porta e a URL do pool é fixa.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.hikari.connection-timeout=1000"
})
class BancoVoltaAoArApiTest {

    private static final Duration PRAZO_RECUPERACAO = Duration.ofSeconds(60);
    private static final int PORTA_HOST = portaLivre();
    private static final GenericContainer<?> BANCO = BancoDeTeste.novoContainer()
            .withCreateContainerCmdModifier(cmd -> cmd.getHostConfig().withPortBindings(
                    new PortBinding(Ports.Binding.bindPort(PORTA_HOST), new ExposedPort(5432))));

    static {
        BANCO.start();
    }

    private static int portaLivre() {
        try (var socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException("Sem porta livre para o banco do teste", e);
        }
    }

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registro) {
        BancoDeTeste.registrar(registro, BANCO);
    }

    @AfterAll
    static void encerrar() {
        BANCO.stop();
    }

    @LocalServerPort
    int porta;

    private ClienteApi.Resposta criarTemplate(ClienteApi api, int n) {
        return api.post("/templates-estruturais", "{\"nome\":\"Recuperação " + n + "\"}",
                Map.of("Idempotency-Key", "recuperacao-" + n + "-" + System.nanoTime()));
    }

    @Test
    @Timeout(180)
    @DisplayName("Banco cai: 503 com Retry-After; banco volta: 201 dentro do prazo, sem reiniciar a aplicação")
    void quedaERecuperacao() throws InterruptedException {
        var api = new ClienteApi(porta);
        criarTemplate(api, 1).status(201);

        var docker = DockerClientFactory.instance().client();
        docker.stopContainerCmd(BANCO.getContainerId()).withTimeout(10).exec();

        long inicio = System.nanoTime();
        var indisponivel = criarTemplate(api, 2).status(503).semDetalhesInternos();
        System.out.println("BancoVoltaAoArApiTest: 503 com o banco parado em "
                + (System.nanoTime() - inicio) / 1_000_000 + " ms");
        assertEquals(ApiExceptionHandler.TENTAR_EM_SEGUNDOS, indisponivel.cabecalho("Retry-After"));

        docker.startContainerCmd(BANCO.getContainerId()).exec();
        long religado = System.nanoTime();
        long limite = religado + PRAZO_RECUPERACAO.toNanos();
        int tentativa = 3;
        while (System.nanoTime() < limite) {
            int status = criarTemplate(api, tentativa++).status();
            if (status == 201) {
                System.out.println("BancoVoltaAoArApiTest: 201 de novo " + (System.nanoTime() - religado) / 1_000_000
                        + " ms após religar o banco");
                return;
            }
            assertEquals(503, status, "enquanto o banco sobe, só 503 é aceitável");
            Thread.sleep(500);
        }
        fail("a escrita não voltou a 201 em " + PRAZO_RECUPERACAO);
    }
}
