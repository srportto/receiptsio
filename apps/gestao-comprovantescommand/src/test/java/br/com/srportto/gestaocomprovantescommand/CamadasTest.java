package br.com.srportto.gestaocomprovantescommand;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Regra de dependência da hexagonal (sem ArchUnit, por varredura dos fontes): {@code domain} só importa {@code java.*}
 * e o próprio domínio; {@code application} só importa {@code java.*}, o domínio e a própria application. Nada de
 * Spring, JPA, Jackson ou infraestrutura para dentro.
 */
class CamadasTest {

    private static final Path RAIZ = Path.of("src/main/java/br/com/srportto/gestaocomprovantescommand");
    private static final String PACOTE = "br.com.srportto.gestaocomprovantescommand.";

    @ParameterizedTest(name = "{0} só importa java.* e {1}")
    @CsvSource({
            "domain, domain",
            "application, domain|application"})
    void importsPermitidos(String camada, String permitidas) throws IOException {
        List<String> prefixos = Stream.concat(Stream.of("java."),
                Stream.of(permitidas.split("\\|")).map(p -> PACOTE + p + ".")).toList();
        try (Stream<Path> arquivos = Files.walk(RAIZ.resolve(camada))) {
            List<String> violacoes = arquivos.filter(a -> a.toString().endsWith(".java")).flatMap(a -> {
                try {
                    return Files.readAllLines(a).stream()
                            .filter(l -> l.startsWith("import "))
                            .map(l -> l.replace("import static ", "").replace("import ", "").replace(";", "").strip())
                            .filter(alvo -> prefixos.stream().noneMatch(alvo::startsWith))
                            .map(alvo -> a.getFileName() + " importa " + alvo);
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            }).toList();
            assertEquals(List.of(), violacoes);
        }
    }
}
