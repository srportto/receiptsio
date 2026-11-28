package br.com.srportto.gestaocomprovantesquery.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

import br.com.srportto.gestaocomprovantesquery.BancoDeTeste;
import br.com.srportto.gestaocomprovantesquery.ClienteApi;
import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.PortBinding;
import com.github.dockerjava.api.model.Ports;
import java.io.IOException;
import java.net.ServerSocket;
import java.time.Duration;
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
 * Recuperação sem reiniciar a aplicação: com o banco no ar a consulta dá 200; o banco cai e as consultas viram 503
 * com Retry-After; o banco volta e, dentro do prazo, as consultas voltam a 200 com o mesmo contexto Spring.
 *
 * <p>Contêiner PRÓPRIO (derrubar o compartilhado quebraria as outras classes). A queda é um {@code docker stop}
 * real (conexão recusada, como num banco reiniciado). {@code stop/start} faz o Docker sortear outra porta no host,
 * e a URL do pool é fixa na subida; por isso a porta do host é fixada antes de criar o contêiner. {@code docker
 * pause} foi descartado: a porta continua aceitando TCP e as conexões ficam penduradas até os timeouts, o que mede
 * timeout e não queda.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.hikari.connection-timeout=1000"
})
class BancoVoltaAoArTest {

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

    @Test
    @Timeout(180)
    @DisplayName("Banco cai: 503 com Retry-After; banco volta: 200 dentro do prazo, sem reiniciar a aplicação")
    void quedaERecuperacao() throws InterruptedException {
        var api = new ClienteApi(porta);
        api.get("/modelos").status(200).cumpreContrato("PaginaModelos");

        var docker = DockerClientFactory.instance().client();
        docker.stopContainerCmd(BANCO.getContainerId()).withTimeout(10).exec();

        var indisponivel = api.get("/modelos").status(503).cumpreContrato("ProblemDetails");
        assertEquals("5", indisponivel.cabecalho("Retry-After"));
        api.get("/modelos/COMPPIX/versoes/2").status(503);

        docker.startContainerCmd(BANCO.getContainerId()).exec();
        // inspeção nova (o Testcontainers guarda a porta da primeira subida): o religado mantém a porta fixada
        var portas = docker.inspectContainerCmd(BANCO.getContainerId()).exec().getNetworkSettings().getPorts();
        assertEquals(String.valueOf(PORTA_HOST),
                portas.getBindings().get(new ExposedPort(5432))[0].getHostPortSpec());

        long limite = System.nanoTime() + PRAZO_RECUPERACAO.toNanos();
        int ultimoStatus = 0;
        while (System.nanoTime() < limite) {
            ultimoStatus = api.get("/modelos").status();
            if (ultimoStatus == 200) {
                api.get("/modelos").status(200).cumpreContrato("PaginaModelos");
                api.get("/modelos/COMPPIX/versoes/2").status(200).cumpreContrato("ModeloDetalhe");
                return;
            }
            assertEquals(503, ultimoStatus, "enquanto o banco sobe, só 503 é aceitável");
            Thread.sleep(500); // espera entre sondas; não é sincronização
        }
        fail("a aplicação não voltou a 200 em " + PRAZO_RECUPERACAO + " (último status " + ultimoStatus + ")");
    }
}
