package br.com.srportto.gestaocomprovantescommand.infrastructure.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.GestaoComprovantescommandApplication;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.StandardEnvironment;

/** Configuração obrigatória do banco ausente derruba a subida, sem Docker e sem banco: a falha vem antes do pool. */
class VerificaConfiguracaoBancoTest {

    @Test
    @DisplayName("Senha da role catalogo_escrita ausente derruba a subida nomeando a variável, sem imprimir valores")
    void senhaAusenteFalhaNaSubida() {
        // Ambiente vazio: nem variáveis do SO nem propriedades do sistema, para o teste não depender da máquina
        var semAmbiente = new StandardEnvironment() {
            @Override
            protected void customizePropertySources(MutablePropertySources fontes) {
                // sem systemEnvironment e sem systemProperties
            }
        };
        var erro = assertThrows(Exception.class,
                () -> new SpringApplicationBuilder(GestaoComprovantescommandApplication.class)
                        .web(WebApplicationType.NONE)
                        .environment(semAmbiente)
                        .properties("DB_NAME=nome_do_banco_secreto")
                        .run());

        var mensagens = new StringBuilder();
        for (Throwable t = erro; t != null; t = t.getCause()) {
            mensagens.append(t.getMessage()).append('\n');
        }
        assertTrue(mensagens.toString().contains("DB_CATALOGO_ESCRITA_PASSWORD"), mensagens.toString());
        assertFalse(mensagens.toString().contains("nome_do_banco_secreto"), "a mensagem não deve repetir valores");
    }
}
