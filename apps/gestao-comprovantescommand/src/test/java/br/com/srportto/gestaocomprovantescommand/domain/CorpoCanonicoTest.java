package br.com.srportto.gestaocomprovantescommand.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.CorpoCanonico;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.HashCorpo;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.NovoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Forma canônica e hash SHA-256 do corpo de criação (idempotência, design D6). */
class CorpoCanonicoTest {

    @Test
    @DisplayName("Forma canônica: ordem fixa, texto escapado, nulo literal")
    void formaCanonica() {
        assertEquals("{\"nome\":\"a\\\"b\\\\c\",\"versao\":2,\"ativo\":true,\"descricao\":null}",
                CorpoCanonico.objeto("nome", "a\"b\\c", "versao", 2, "ativo", true, "descricao", null));
    }

    @Test
    @DisplayName("Mesmo pedido, mesmo hash (descrição ausente = nula); pedido diferente, hash diferente")
    void hash() {
        String semDescricao = HashCorpo.de(NovoTemplate.de(new Validacao(), "Estrutura DOC v1", null));
        assertEquals(64, semDescricao.length());
        assertTrue(semDescricao.matches("[0-9a-f]{64}"));
        assertEquals(semDescricao, HashCorpo.de(NovoTemplate.de(new Validacao(), "Estrutura DOC v1", null)));
        assertNotEquals(semDescricao, HashCorpo.de(NovoTemplate.de(new Validacao(), "Estrutura DOC v2", null)));
        assertNotEquals(semDescricao, HashCorpo.de(NovoTemplate.de(new Validacao(), "Estrutura DOC v1", "")));
    }
}
