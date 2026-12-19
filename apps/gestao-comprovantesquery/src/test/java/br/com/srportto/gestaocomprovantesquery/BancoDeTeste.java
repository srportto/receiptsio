package br.com.srportto.gestaocomprovantesquery;

import com.github.dockerjava.api.exception.NotFoundException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.BindMode;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/**
 * PostgreSQL real dos testes: a imagem do catálogo (com pg_cron, pg_partman e pgvector) e as migrations de
 * {@code infra/local/postgres/migrations}, aplicadas pelo entrypoint como no docker compose. Um único contêiner
 * por execução, compartilhado entre as classes de teste.
 *
 * <p>A pasta inteira de migrations é montada, da v1.0.00 à v1.0.10 (schema {@code comprovantes}, tabela dos
 * comprovantes emitidos). Os dados do catálogo são os do seed (a partir da v1.0.07). A aplicação só lê; quem
 * precisar preparar dados (por exemplo, emitir comprovantes de teste) ou travar tabelas usa {@link #conexaoAdmin()}.
 */
public final class BancoDeTeste {

    /** Imagem construída por {@code docker compose ... build} em infra/local/postgres. */
    public static final String IMAGEM = "postgres18-receiptsio-extras-partman_cron_vector:1.0";

    public static final String BANCO = "db_catalogo_teste";
    private static final String USUARIO_ADMIN = "admin_teste";
    private static final String SENHA_ADMIN = "senha_admin_teste";
    private static final String SENHA_LEITURA = "senha_leitura_teste";
    private static final String SENHA_ESCRITA = "senha_escrita_teste";

    private static final GenericContainer<?> CONTAINER;

    static {
        CONTAINER = novoContainer();
        CONTAINER.start();
    }

    /**
     * Contêiner novo (ainda não iniciado) com a imagem, as roles e as migrations do catálogo. O compartilhado usa
     * este; teste que derruba o banco cria o seu próprio para não afetar as outras classes.
     */
    public static GenericContainer<?> novoContainer() {
        exigirImagem();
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

    private BancoDeTeste() {
    }

    private static void exigirImagem() {
        try {
            DockerClientFactory.instance().client().inspectImageCmd(IMAGEM).exec();
        } catch (NotFoundException e) {
            throw new IllegalStateException("Imagem " + IMAGEM + " não existe neste Docker. Construa-a antes: "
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
        return urlJdbc(CONTAINER);
    }

    public static String urlJdbc(GenericContainer<?> container) {
        return "jdbc:postgresql://" + container.getHost() + ":" + container.getMappedPort(5432) + "/" + BANCO;
    }

    /** Aponta a aplicação para o banco do teste, com a role de leitura (a mesma que roda em produção). */
    public static void registrar(DynamicPropertyRegistry registro) {
        registrar(registro, BancoDeTeste::urlJdbc);
    }

    /** Idem, para um contêiner próprio do teste. */
    public static void registrar(DynamicPropertyRegistry registro, GenericContainer<?> container) {
        registrar(registro, () -> urlJdbc(container));
    }

    private static void registrar(DynamicPropertyRegistry registro, java.util.function.Supplier<Object> url) {
        registro.add("spring.datasource.url", url);
        registro.add("spring.datasource.username", () -> "catalogo_leitura");
        registro.add("spring.datasource.password", () -> SENHA_LEITURA);
    }

    /** DataSource simples (sem pool) com a role de leitura, para montar o adaptador fora do contexto Spring. */
    public static DataSource dataSourceLeitura() {
        return new DriverManagerDataSource(urlJdbc(), "catalogo_leitura", SENHA_LEITURA);
    }

    /** Conexão de superusuário, para travar tabelas e conferir contagens fora da aplicação. */
    public static Connection conexaoAdmin() throws SQLException {
        return DriverManager.getConnection(urlJdbc(), USUARIO_ADMIN, SENHA_ADMIN);
    }

    /** Conexão de superusuário a um contêiner próprio do teste (ver {@link #novoContainer()}). */
    public static Connection conexaoAdmin(GenericContainer<?> container) throws SQLException {
        return DriverManager.getConnection(urlJdbc(container), USUARIO_ADMIN, SENHA_ADMIN);
    }

    /** Conexão como a role de leitura, a mesma credencial que a aplicação usa. */
    public static Connection conexaoLeitura() throws SQLException {
        return DriverManager.getConnection(urlJdbc(), "catalogo_leitura", SENHA_LEITURA);
    }
}
