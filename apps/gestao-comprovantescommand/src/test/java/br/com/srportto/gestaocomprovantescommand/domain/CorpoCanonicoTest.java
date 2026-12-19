package br.com.srportto.gestaocomprovantescommand.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.CorpoCanonico;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.HashCorpo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.ClonagemModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.NovoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import java.util.LinkedHashMap;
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

    @Test
    @DisplayName("Com origem, a forma canônica traz idTemplateOrigem; origens diferentes geram hashes diferentes")
    void origemEntraNoHash() {
        String origemA = "019ac9a0-0000-7000-8000-0000000000c3";
        String origemB = "019ac9a0-0000-7000-8000-0000000000d4";
        var comA = NovoTemplate.de(new Validacao(), "Estrutura DOC v1", null, origemA);
        assertEquals("{\"nome\":\"Estrutura DOC v1\",\"descricao\":null,\"idTemplateOrigem\":\"" + origemA + "\"}",
                comA.canonico());
        assertNotEquals(HashCorpo.de(NovoTemplate.de(new Validacao(), "Estrutura DOC v1", null)), HashCorpo.de(comA));
        assertNotEquals(HashCorpo.de(comA), HashCorpo.de(NovoTemplate.de(new Validacao(), "Estrutura DOC v1", null,
                origemB)));
        assertEquals(HashCorpo.de(comA), HashCorpo.de(NovoTemplate.de(new Validacao(), "Estrutura DOC v1", null,
                origemA)));
    }

    @Test
    @DisplayName("Clone com template informado entra na forma canônica; sem ele, a forma e o hash são os de antes")
    void cloneComTemplateEntraNoHash() {
        String variavel = "019ad0c0-0000-7000-8000-000000000502";
        var comVariavel = ClonagemModelo.de(new Validacao(), null, null, variavel);
        assertEquals("{\"descricao\":null,\"idTemplateVariavel\":\"" + variavel + "\"}", comVariavel.canonico());
        assertNotEquals(HashCorpo.de(ClonagemModelo.de(new Validacao(), null)), HashCorpo.de(comVariavel));
        assertEquals("{\"descricao\":null}", ClonagemModelo.de(new Validacao(), null).canonico());
    }

    @Test
    @DisplayName("Mapa na forma canônica: chaves ordenadas; mesma emissão em ordens diferentes dá o mesmo hash")
    void mapaComChavesOrdenadas() {
        var ordemA = new LinkedHashMap<String, Object>();
        ordemA.put("b", "x");
        ordemA.put("a", 1);
        ordemA.put("c", null);
        var ordemB = new LinkedHashMap<String, Object>();
        ordemB.put("a", 1);
        ordemB.put("c", null);
        ordemB.put("b", "x");
        assertEquals("{\"valores\":{\"a\":1,\"b\":\"x\",\"c\":null}}", CorpoCanonico.objeto("valores", ordemA));
        assertEquals(HashCorpo.de(() -> CorpoCanonico.objeto("valores", ordemA)),
                HashCorpo.de(() -> CorpoCanonico.objeto("valores", ordemB)));
    }

    /*
     * Hashes fixados antes da inclusão de idTemplateOrigem (criação de template) e dos ids de template (clone): corpos
     * sem essas propriedades têm de continuar com o mesmo hash, senão um retry que atravesse o deploy vira 422.
     */
    @Test
    @DisplayName("Template sem origem: hash igual ao de antes da change (fixado)")
    void hashDeTemplateSemOrigemFixado() {
        assertEquals("e48ded8893121b602213d0aa7db041e459bb08b30cb42817d9f7e02589d1c1a6",
                HashCorpo.de(NovoTemplate.de(new Validacao(), "Estrutura DOC v1", null)));
    }

    @Test
    @DisplayName("Clone sem template e sem descrição (corpo {}): hash igual ao de antes da change (fixado)")
    void hashDeCloneVazioFixado() {
        assertEquals("b1edebfb2eab4ae65e3764ff5c0b3aa3a06174be579b9a72f83e35c1dd29f863",
                HashCorpo.de(ClonagemModelo.de(new Validacao(), null)));
    }

    @Test
    @DisplayName("Clone só com descrição: hash igual ao de antes da change (fixado)")
    void hashDeCloneComDescricaoFixado() {
        assertEquals("9966192078c02637274c45b0a74607716dea6896d0317377f6d29453a8edf94b",
                HashCorpo.de(ClonagemModelo.de(new Validacao(), "PIX v4 com QR")));
    }
}
