package br.com.srportto.gestaocomprovantescommand;

import com.github.dockerjava.api.exception.NotFoundException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.BindMode;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/**
 * PostgreSQL real dos testes: a imagem do catálogo (com pg_cron, pg_partman e pgvector) e a pasta inteira de
 * migrations {@code infra/local/postgres/migrations} (incluindo a v1.0.10, que cria o schema {@code comprovantes}),
 * montada como READ_ONLY em {@code /docker-entrypoint-initdb.d} e aplicada pelo entrypoint como no docker compose.
 * Um único contêiner por execução, compartilhado entre as classes de teste.
 *
 * <p>A aplicação conecta com a role real {@code catalogo_escrita}. Quem precisar travar linhas ou conferir dados fora
 * da aplicação usa {@link #conexaoAdmin()}.
 */
public final class BancoDeTeste {

    /** Imagem construída por {@code docker compose ... build} em infra/local/postgres. */
    public static final String IMAGEM = "postgres18-receiptsio-extras-partman_cron_vector:1.0";

    public static final String BANCO = "db_catalogo_teste";
    public static final String ROLE_ESCRITA = "catalogo_escrita";
    private static final String USUARIO_ADMIN = "admin_teste";
    private static final String SENHA_ADMIN = "senha_admin_teste";
    private static final String SENHA_LEITURA = "senha_leitura_teste";
    private static final String SENHA_ESCRITA = "senha_escrita_teste";

    private static final GenericContainer<?> CONTAINER;

    static {
        CONTAINER = novoContainer();
        CONTAINER.start();
    }

    private BancoDeTeste() {
    }

    /**
     * Contêiner novo (ainda não iniciado) com a imagem, as roles e as migrations do catálogo. O compartilhado usa
     * este; teste que derruba o banco cria o seu próprio para não afetar as outras classes.
     */
    public static GenericContainer<?> novoContainer() {
        exigirImagem(IMAGEM);
        return new GenericContainer<>(IMAGEM)
                .withEnv("POSTGRES_DB", BANCO)
                .withEnv("POSTGRES_USER", USUARIO_ADMIN)
                .withEnv("POSTGRES_PASSWORD", SENHA_ADMIN)
                .withEnv("DB_CATALOGO_LEITURA_PASSWORD", SENHA_LEITURA)
                .withEnv("DB_CATALOGO_ESCRITA_PASSWORD", SENHA_ESCRITA)
                .withCommand("postgres",
                        "-c", "shared_preload_libraries=pg_partman_bgw,pg_cron",
                        "-c", "cron.database_name=" + BANCO)
                .withFileSystemBind(pastaMigrations().toString(), "/docker-entrypoint-initdb.d", BindMode.READ_ONLY)
                .withExposedPorts(5432)
                // o entrypoint sobe um servidor temporário para as migrations e depois o definitivo: 2 mensagens
                .waitingFor(Wait.forLogMessage(".*database system is ready to accept connections.*\\s", 2)
                        .withStartupTimeout(Duration.ofMinutes(3)));
    }

    /** Falha com instrução de como construir a imagem, em vez do erro genérico de pull do Testcontainers. */
    static void exigirImagem(String imagem) {
        try {
            DockerClientFactory.instance().client().inspectImageCmd(imagem).exec();
        } catch (NotFoundException e) {
            throw new IllegalStateException("Imagem " + imagem + " não existe neste Docker. Construa-a antes: "
                    + "cd infra/local/postgres && docker compose --env-file ../../../.env -f postgres-db-v18.yml build",
                    e);
        }
    }

    private static Path pastaMigrations() {
        Path pasta = Path.of("").toAbsolutePath().resolve("../../infra/local/postgres/migrations").normalize();
        if (!Files.isDirectory(pasta)) {
            throw new IllegalStateException("Pasta de migrations não encontrada: " + pasta);
        }
        return pasta;
    }

    public static String urlJdbc() {
        return "jdbc:postgresql://" + CONTAINER.getHost() + ":" + CONTAINER.getMappedPort(5432) + "/" + BANCO;
    }

    /**
     * Aponta a aplicação para o banco do teste preenchendo as mesmas variáveis do ambiente real ({@code DB_HOST},
     * {@code DB_PORT}, {@code DB_NAME}, {@code DB_CATALOGO_ESCRITA_PASSWORD}). Assim a URL do application.yml, com as
     * opções de sessão (statement_timeout, lock_timeout), é exercitada como está.
     */
    public static void registrar(DynamicPropertyRegistry registro) {
        registrar(registro, CONTAINER);
    }

    /** Idem, para um contêiner próprio do teste. */
    public static void registrar(DynamicPropertyRegistry registro, GenericContainer<?> container) {
        registro.add("DB_HOST", container::getHost);
        registro.add("DB_PORT", () -> container.getMappedPort(5432));
        registro.add("DB_NAME", () -> BANCO);
        registro.add("DB_CATALOGO_ESCRITA_PASSWORD", () -> SENHA_ESCRITA);
    }

    /** Conexão de superusuário, para travar linhas e conferir dados fora da aplicação. */
    public static Connection conexaoAdmin() throws SQLException {
        return DriverManager.getConnection(urlJdbc(), USUARIO_ADMIN, SENHA_ADMIN);
    }

    /** Conexão como a role de escrita, a mesma credencial que a aplicação usa. */
    public static Connection conexaoEscrita() throws SQLException {
        return DriverManager.getConnection(urlJdbc(), ROLE_ESCRITA, SENHA_ESCRITA);
    }
}
