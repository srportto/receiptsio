package br.com.srportto.gestaocomprovantesquery.infrastructure.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantesquery.GestaoComprovantesqueryApplication;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.StandardEnvironment;

/** Configuração obrigatória do banco ausente derruba a subida, sem Docker e sem banco: a falha vem antes do pool. */
class VerificaConfiguracaoBancoTest {

    @Test
    @DisplayName("Senha da role ausente derruba a subida nomeando a variável, sem imprimir valores")
    void senhaAusenteFalhaNaSubida() {
        // Ambiente vazio: nem variáveis do SO nem propriedades do sistema, para o teste não depender da máquina
        var semAmbiente = new StandardEnvironment() {
            @Override
            protected void customizePropertySources(MutablePropertySources fontes) {
                // sem systemEnvironment e sem systemProperties
            }
        };
        var erro = assertThrows(Exception.class, () -> new SpringApplicationBuilder(GestaoComprovantesqueryApplication.class)
                .web(WebApplicationType.NONE)
                .environment(semAmbiente)
                .properties("DB_NAME=nome_do_banco_secreto")
                .run());

        var mensagens = new StringBuilder();
        for (Throwable t = erro; t != null; t = t.getCause()) {
            mensagens.append(t.getMessage()).append('\n');
        }
        assertTrue(mensagens.toString().contains("DB_CATALOGO_LEITURA_PASSWORD"), mensagens.toString());
        assertFalse(mensagens.toString().contains("nome_do_banco_secreto"), "a mensagem não deve repetir valores");
    }
}
