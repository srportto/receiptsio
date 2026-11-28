package br.com.srportto.gestaocomprovantescommand;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import jakarta.persistence.Column;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Garantias estáticas (tarefa 7.4): sem springdoc, io.swagger nem Spring Security no classpath nem no código; nenhuma
 * rota escreve {@code situacao} (a coluna só entra no INSERT, sempre RASCUNHO).
 */
class GarantiasEstaticasTest {

    private static final Path CODIGO = Path.of("src/main/java");
    private static final String PERSISTENCIA = "br.com.srportto.gestaocomprovantescommand.infrastructure.persistence.";

    @ParameterizedTest(name = "{0} fora do classpath")
    @ValueSource(strings = {
            "org.springframework.security.core.Authentication",
            "org.springframework.security.config.annotation.web.builders.HttpSecurity",
            "org.springdoc.core.configuration.SpringDocConfiguration",
            "io.swagger.v3.oas.annotations.Operation"})
    void dependenciaAusente(String classe) {
        assertThrows(ClassNotFoundException.class, () -> Class.forName(classe));
    }

    @Test
    @DisplayName("Código da aplicação sem springdoc, io.swagger, Spring Security nem CORS")
    void codigoSemAnotacoesDeContratoNemSeguranca() throws IOException {
        try (Stream<Path> arquivos = Files.walk(CODIGO)) {
            List<String> ocorrencias = arquivos.filter(a -> a.toString().endsWith(".java")).flatMap(a -> {
                try {
                    return Files.readAllLines(a).stream()
                            .filter(l -> l.contains("springdoc") || l.contains("io.swagger")
                                    || l.contains("springframework.security") || l.contains("@CrossOrigin"))
                            .map(l -> a.getFileName() + ": " + l.strip());
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            }).toList();
            assertEquals(List.of(), ocorrencias);
        }
    }

    @ParameterizedTest(name = "{0}.situacao não é atualizável")
    @ValueSource(strings = {"ModeloEntity", "TemplateEstruturalEntity", "TemplateVariavelEntity"})
    void situacaoNuncaEntraNoUpdate(String entidade) throws Exception {
        Column coluna = Class.forName(PERSISTENCIA + entidade).getDeclaredField("situacao").getAnnotation(Column.class);
        assertFalse(coluna.updatable(), entidade + ".situacao entraria no UPDATE");
    }

    @Test
    @DisplayName("Nenhuma propriedade de entrada dos controllers aceita situacao")
    void controllersNaoLeemSituacao() throws IOException {
        try (Stream<Path> arquivos = Files.walk(CODIGO.resolve("br/com/srportto/gestaocomprovantescommand/"
                + "infrastructure/web"))) {
            List<String> ocorrencias = arquivos.filter(a -> a.getFileName().toString().endsWith("Controller.java"))
                    .filter(a -> {
                        try {
                            return Files.readString(a).contains("\"situacao\"");
                        } catch (IOException e) {
                            throw new IllegalStateException(e);
                        }
                    }).map(Path::toString).toList();
            assertEquals(List.of(), ocorrencias);
        }
    }
}
