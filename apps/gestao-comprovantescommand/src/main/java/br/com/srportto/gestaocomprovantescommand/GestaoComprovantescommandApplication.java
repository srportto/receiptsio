package br.com.srportto.gestaocomprovantescommand;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Classe principal da API de edição do catálogo de modelos de comprovante. */
@SpringBootApplication
public class GestaoComprovantescommandApplication {

    // main clássico: o plugin do Spring Boot 4.0.7 não reconhece o "void main()" instance-main do JDK 25.
    public static void main(String[] args) {
        SpringApplication.run(GestaoComprovantescommandApplication.class, args);
    }
}
