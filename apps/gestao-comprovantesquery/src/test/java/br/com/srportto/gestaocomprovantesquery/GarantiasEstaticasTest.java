package br.com.srportto.gestaocomprovantesquery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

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
 * Garantias estáticas (tarefa 7.3): sem springdoc, io.swagger nem Spring Security no classpath nem no código; sem
 * {@code @CrossOrigin} (o portal fala com a API pelo proxy do Vite). Espelho do {@code GarantiasEstaticasTest} da
 * gestao-comprovantescommand, sem os testes de entidade JPA (esta aplicação não tem JPA).
 */
class GarantiasEstaticasTest {

    private static final Path CODIGO = Path.of("src/main/java");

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
}