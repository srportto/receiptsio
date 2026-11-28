package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ConflitoNoBancoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.Alteracao;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AlteracaoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.NovoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Nome;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Ordem;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.PosicaoIndexador;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesEstruturais;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesVariaveis;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Templates e associações no banco real: UUIDv7, ida e volta do seed, data de criação intocada, substituição da lista
 * com troca de ordem/indexadores e reaproveitamento de ordem (constraints deferidas), versão do template incrementada
 * e violação deferida no commit traduzida para 409.
 */
class TemplatesJpaTest extends IntegracaoPersistencia {

    @Autowired
    TemplatesEstruturais estruturais;
    @Autowired
    TemplatesVariaveis variaveis;
    @Autowired
    Transacao transacao;

    private static IdCampo campo(String nome) {
        return new IdCampo(Admin.numero("SELECT min(id_campo) FROM catalogo.campo WHERE nome_campo = ?", nome));
    }

    private static AssociacaoEstrutural assoc(String campo, int ordem, Integer indexador) {
        return new AssociacaoEstrutural(campo(campo), new Ordem(ordem), false,
                indexador == null ? null : new PosicaoIndexador(indexador), null);
    }

    private TemplateEstrutural novoEstrutural(String nome) {
        return transacao.executar(() -> estruturais.criar(new NovoTemplate(new Nome(nome), null)));
    }

    private TemplateEstrutural substituir(IdTemplate id, List<AssociacaoEstrutural> lista) {
        return transacao.executar(() -> {
            TemplateEstrutural atual = estruturais.buscar(id).orElseThrow();
            return estruturais.substituirCampos(atual.substituirCampos(lista, AGORA));
        });
    }

    private static long versaoNoBanco(IdTemplate id) {
        return Admin.numero("SELECT data_version FROM catalogo.template_estrutural WHERE id_template_estrutural = ?",
                id.valor());
    }

    private static List<Object> camposPorOrdem(IdTemplate id) {
        return Admin.coluna("SELECT c.nome_campo || ':' || coalesce(tec.posicao_indexador::text, '-') "
                + "FROM catalogo.template_estrutural_campo tec JOIN catalogo.campo c USING (id_campo) "
                + "WHERE tec.id_template_estrutural = ? ORDER BY tec.ordem", id.valor());
    }

    @Test
    @DisplayName("Template estrutural do seed: situação e associações em ordem, iguais às do banco")
    void seed() {
        var id = new IdTemplate((UUID) Admin.valor("SELECT id_template_estrutural FROM catalogo.template_estrutural "
                + "WHERE nome_template = 'Estrutura PIX v3 (rascunho)'"));
        TemplateEstrutural template = transacao.consultar(() -> estruturais.buscar(id)).orElseThrow();
        assertEquals(SituacaoTemplate.RASCUNHO, template.situacao());
        assertEquals(camposPorOrdem(id).size(), template.campos().size());
        assertTrue(template.campos().getFirst().ordem().valor() <= template.campos().getLast().ordem().valor());
        assertTrue(transacao.consultar(() -> estruturais.existe(id)));
    }

    @Test
    @DisplayName("Criar template: id UUIDv7 gerado pela aplicação, RASCUNHO, sem campos, versão 0")
    void criarUuidV7() {
        TemplateEstrutural criado = novoEstrutural("IT Estrutura UUIDv7");
        assertEquals(7, criado.idTemplate().valor().version());
        assertEquals(SituacaoTemplate.RASCUNHO, criado.situacao());
        assertTrue(criado.campos().isEmpty());
        assertEquals(0, criado.versaoControle());
        assertEquals("RASCUNHO", Admin.valor("SELECT situacao FROM catalogo.template_estrutural "
                + "WHERE id_template_estrutural = ?", criado.idTemplate().valor()));
    }

    @Test
    @DisplayName("Renomear: versão sobe e data_hora_criacao fica intocada no banco")
    void alterarNaoTocaCriacao() {
        var id = novoEstrutural("IT Estrutura renomear").idTemplate();
        Object criacao = Admin.valor("SELECT data_hora_criacao FROM catalogo.template_estrutural "
                + "WHERE id_template_estrutural = ?", id.valor());
        TemplateEstrutural alterado = transacao.executar(() -> {
            TemplateEstrutural atual = estruturais.buscar(id).orElseThrow();
            return estruturais.alterar(atual.alterar(new AlteracaoTemplate(
                    Alteracao.define(new Nome("IT Estrutura renomeada")), Alteracao.define(new Descricao("d"))),
                    AGORA));
        });
        assertEquals(1, alterado.versaoControle());
        assertEquals("IT Estrutura renomeada", alterado.nome().valor());
        assertEquals(criacao, Admin.valor("SELECT data_hora_criacao FROM catalogo.template_estrutural "
                + "WHERE id_template_estrutural = ?", id.valor()));
        assertEquals(1L, versaoNoBanco(id));
    }

    @Test
    @DisplayName("Trocar ordens e indexadores numa só chamada; cada substituição sobe a versão em 1")
    void trocarOrdemEIndexadores() {
        var id = novoEstrutural("IT Estrutura troca").idTemplate();
        TemplateEstrutural primeira = substituir(id, List.of(assoc("id_transacao", 1, 1),
                assoc("chave_pix_recebedor", 2, 2), assoc("valor", 3, null)));
        assertEquals(1, primeira.versaoControle());
        assertEquals(1L, versaoNoBanco(id));

        TemplateEstrutural segunda = substituir(id, List.of(assoc("id_transacao", 2, 2),
                assoc("chave_pix_recebedor", 1, 1), assoc("valor", 3, null)));
        assertEquals(2, segunda.versaoControle());
        assertEquals(2L, versaoNoBanco(id));
        assertEquals(List.of("chave_pix_recebedor:1", "id_transacao:2", "valor:-"), camposPorOrdem(id));
    }

    @Test
    @DisplayName("Retirar campo e reaproveitar a ordem dele na mesma chamada")
    void retirarEReaproveitarOrdem() {
        var id = novoEstrutural("IT Estrutura retirada").idTemplate();
        substituir(id, List.of(assoc("id_transacao", 1, 1), assoc("valor", 2, null), assoc("data_hora_transacao", 3,
                null)));
        substituir(id, List.of(assoc("id_transacao", 1, 1), assoc("data_hora_transacao", 2, null),
                assoc("chave_pix_recebedor", 3, null)));
        assertEquals(List.of("id_transacao:1", "data_hora_transacao:-", "chave_pix_recebedor:-"),
                camposPorOrdem(id));
    }

    @Test
    @DisplayName("Violação de unicidade deferida aparece no commit e vira 409; nada muda")
    void violacaoDeferida() {
        var id = novoEstrutural("IT Estrutura deferida").idTemplate();
        substituir(id, List.of(assoc("id_transacao", 1, 1), assoc("valor", 2, null)));
        // lista montada sem a validação da aplicação: duas associações com ordem 1 (corrida simulada)
        assertThrows(ConflitoNoBancoException.class,
                () -> substituir(id, List.of(assoc("id_transacao", 1, 1), assoc("valor", 1, null))));
        assertEquals(List.of("id_transacao:1", "valor:-"), camposPorOrdem(id));
        assertEquals(1L, versaoNoBanco(id));
    }

    @Test
    @DisplayName("Template variável: criar, substituir a lista e reler")
    void variavel() {
        TemplateVariavel criado = transacao.executar(
                () -> variaveis.criar(new NovoTemplate(new Nome("IT Variáveis"), new Descricao("v"))));
        assertEquals(7, criado.idTemplate().valor().version());
        var lista = List.of(new AssociacaoVariavel(campo("valor"), new Ordem(2), true, new Descricao("no template")),
                new AssociacaoVariavel(campo("id_transacao"), new Ordem(1), false, null));
        TemplateVariavel salvo = transacao.executar(() -> variaveis.substituirCampos(
                variaveis.buscar(criado.idTemplate()).orElseThrow().substituirCampos(lista, AGORA)));
        assertEquals(1, salvo.versaoControle());
        TemplateVariavel relido = transacao.consultar(() -> variaveis.buscar(criado.idTemplate())).orElseThrow();
        assertEquals(campo("id_transacao"), relido.campos().getFirst().idCampo());
        assertEquals("no template", relido.campos().getLast().descricaoCampoTemplate().valor());
        assertNull(relido.campos().getFirst().descricaoCampoTemplate());
    }
}
