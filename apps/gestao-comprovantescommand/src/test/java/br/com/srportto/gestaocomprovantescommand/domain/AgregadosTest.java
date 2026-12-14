package br.com.srportto.gestaocomprovantescommand.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.domain.exception.EntradaInvalidaException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ModeloPublicadoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.TemplatePublicadoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.VersaoDesatualizadaException;
import br.com.srportto.gestaocomprovantescommand.domain.model.Alteracao;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.AlteracaoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.ClonagemModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.Modelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AlteracaoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.NovoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.ErroValidacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Nome;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Ordem;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.PosicaoIndexador;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Versao;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Regras dos agregados Modelo, TemplateEstrutural e TemplateVariavel, e o cálculo da diferença de associações. */
class AgregadosTest {

    static final OffsetDateTime CRIACAO = OffsetDateTime.parse("2026-11-01T10:00:00-03:00");
    static final OffsetDateTime AGORA = OffsetDateTime.parse("2026-11-28T12:00:00-03:00");
    static final IdTemplate TE1 = new IdTemplate(UUID.randomUUID());
    static final IdTemplate TE2 = new IdTemplate(UUID.randomUUID());
    static final IdTemplate TV1 = new IdTemplate(UUID.randomUUID());

    static Modelo modelo(SituacaoModelo situacao) {
        return new Modelo(new ChaveModelo(new IdModelo("COMPPIX"), new Versao(3)), new Descricao("PIX v3"),
                situacao, TE1, TV1, 4, CRIACAO, CRIACAO);
    }

    static AssociacaoEstrutural estrutural(long idCampo, int ordem, Integer indexador) {
        return new AssociacaoEstrutural(new IdCampo(idCampo), new Ordem(ordem), false,
                indexador == null ? null : new PosicaoIndexador(indexador), null);
    }

    static TemplateEstrutural templateEstrutural(SituacaoTemplate situacao, List<AssociacaoEstrutural> campos) {
        return new TemplateEstrutural(TE1, new Nome("Estrutura PIX v3"), new Descricao("rascunho"), situacao, 2,
                CRIACAO, CRIACAO, campos);
    }

    // ---------------------------------------------------------------- Modelo

    @Test
    @DisplayName("Modelo em RASCUNHO: troca descrição e template; o ausente no patch não muda; data renovada")
    void alteraModeloRascunho() {
        var alteracao = new AlteracaoModelo(Alteracao.define(new Descricao("nova")), Alteracao.define(TE2),
                Alteracao.mantem());
        Modelo alterado = modelo(SituacaoModelo.RASCUNHO).alterar(alteracao, AGORA);
        assertEquals("nova", alterado.descricao().valor());
        assertEquals(TE2, alterado.idTemplateEstrutural());
        assertEquals(TV1, alterado.idTemplateVariavel());
        assertEquals(AGORA, alterado.dataHoraAtualizacao());
        assertEquals(4, alterado.versaoControle(), "a versão de controle sobe na gravação, não no domínio");
    }

    @Test
    @DisplayName("Template nulo no patch desvincula a parte")
    void desvinculaParte() {
        var alteracao = new AlteracaoModelo(Alteracao.mantem(), Alteracao.mantem(), Alteracao.define(null));
        assertNull(modelo(SituacaoModelo.RASCUNHO).alterar(alteracao, AGORA).idTemplateVariavel());
    }

    @ParameterizedTest(name = "modelo {0} é imutável")
    @EnumSource(value = SituacaoModelo.class, names = {"ATIVO", "INATIVO"})
    void modeloPublicado(SituacaoModelo situacao) {
        var alteracao = new AlteracaoModelo(Alteracao.define(new Descricao("x")), Alteracao.mantem(),
                Alteracao.mantem());
        assertThrows(ModeloPublicadoException.class, () -> modelo(situacao).alterar(alteracao, AGORA));
    }

    @Test
    @DisplayName("If-Match diferente da versão de controle: 412")
    void versaoDesatualizada() {
        assertThrows(VersaoDesatualizadaException.class, () -> modelo(SituacaoModelo.RASCUNHO).conferirVersao(3));
        modelo(SituacaoModelo.RASCUNHO).conferirVersao(4);
    }

    @Test
    @DisplayName("Patch do modelo: vazio, descrição nula e UUID inválido são erros de entrada, todos juntos")
    void patchDoModeloInvalido() {
        assertEquals(List.of("corpo"), parametros(v -> AlteracaoModelo.de(v, Alteracao.mantem(),
                Alteracao.mantem(), Alteracao.mantem())));
        assertEquals(List.of("descricao", "idTemplateEstrutural"), parametros(v -> AlteracaoModelo.de(v,
                Alteracao.define(null), Alteracao.define("nao-uuid"), Alteracao.mantem())));
    }

    // ---------------------------------------------------------------- Template estrutural

    @Test
    @DisplayName("Template em RASCUNHO: renomeia e limpa a descrição")
    void alteraTemplateRascunho() {
        var alteracao = new AlteracaoTemplate(Alteracao.define(new Nome("Estrutura PIX v3b")),
                Alteracao.define(null));
        var alterado = templateEstrutural(SituacaoTemplate.RASCUNHO, List.of()).alterar(alteracao, AGORA);
        assertEquals("Estrutura PIX v3b", alterado.nome().valor());
        assertNull(alterado.descricao());
        assertEquals(AGORA, alterado.dataHoraAtualizacao());
    }

    @Test
    @DisplayName("Template PUBLICADO: alterar e substituir campos são recusados (409, crie outro template)")
    void templatePublicado() {
        var publicado = templateEstrutural(SituacaoTemplate.PUBLICADO, List.of(estrutural(1, 1, 1)));
        var erro = assertThrows(TemplatePublicadoException.class, () -> publicado.alterar(
                new AlteracaoTemplate(Alteracao.define(new Nome("x")), Alteracao.mantem()), AGORA));
        assertTrue(erro.getMessage().contains("crie outro template"));
        assertThrows(TemplatePublicadoException.class, () -> publicado.substituirCampos(List.of(), AGORA));
        var variavel = new TemplateVariavel(TV1, new Nome("Var"), null, SituacaoTemplate.PUBLICADO, 0, CRIACAO,
                CRIACAO, List.of());
        assertThrows(TemplatePublicadoException.class, () -> variavel.substituirCampos(List.of(), AGORA));
    }

    @Test
    @DisplayName("Patch do template: nome nulo e nome acima de 100 caracteres são erros de entrada")
    void patchDoTemplateInvalido() {
        assertEquals(List.of("nome"), parametros(v -> AlteracaoTemplate.de(v, Alteracao.define(null),
                Alteracao.mantem())));
        assertEquals(List.of("nome"), parametros(v -> AlteracaoTemplate.de(v, Alteracao.define("n".repeat(101)),
                Alteracao.mantem())));
    }

    @Test
    @DisplayName("Clone: template informado malformado é erro de entrada apontando a propriedade")
    void templateMalformadoNoClone() {
        assertEquals(List.of("idTemplateEstrutural"), parametros(v -> ClonagemModelo.de(v, null, "nao-uuid", null)));
    }

    @Test
    @DisplayName("Criação de template: idTemplateOrigem malformado é erro de entrada apontando a propriedade")
    void origemMalformadaNaCriacao() {
        assertEquals(List.of("idTemplateOrigem"), parametros(v -> NovoTemplate.de(v, "Estrutura DOC v1", null,
                "nao-uuid")));
    }

    @Test
    @DisplayName("Incluir campos num template vazio: três inclusões e lista final em ordem crescente")
    void incluirCampos() {
        var lista = List.of(estrutural(3, 3, null), estrutural(1, 1, 1), estrutural(2, 2, null));
        var substituicao = templateEstrutural(SituacaoTemplate.RASCUNHO, List.of()).substituirCampos(lista, AGORA);
        assertEquals(3, substituicao.diferenca().incluir().size());
        assertTrue(substituicao.diferenca().alterar().isEmpty());
        assertEquals(List.of(1, 2, 3), substituicao.template().campos().stream().map(a -> a.ordem().valor()).toList());
        assertEquals(AGORA, substituicao.template().dataHoraAtualizacao());
    }

    @Test
    @DisplayName("Trocar ordens e indexadores entre dois campos: duas alterações, nenhuma inclusão ou remoção")
    void trocarOrdemEIndexadores() {
        var atual = templateEstrutural(SituacaoTemplate.RASCUNHO,
                List.of(estrutural(10, 1, 1), estrutural(20, 2, 2), estrutural(30, 3, null)));
        var substituicao = atual.substituirCampos(
                List.of(estrutural(10, 2, 2), estrutural(20, 1, 1), estrutural(30, 3, null)), AGORA);
        var diferenca = substituicao.diferenca();
        assertEquals(List.of(10L, 20L), diferenca.alterar().stream().map(a -> a.idCampo().valor()).toList());
        assertTrue(diferenca.incluir().isEmpty() && diferenca.remover().isEmpty());
        assertEquals(20L, substituicao.template().campos().getFirst().idCampo().valor());
    }

    @Test
    @DisplayName("Retirar campo da lista: uma remoção; a ordem dele pode ser reaproveitada por outro")
    void retirarCampo() {
        var atual = templateEstrutural(SituacaoTemplate.RASCUNHO,
                List.of(estrutural(10, 1, null), estrutural(20, 2, null), estrutural(30, 3, null)));
        var diferenca = atual.substituirCampos(List.of(estrutural(10, 1, null), estrutural(30, 2, null)), AGORA)
                .diferenca();
        assertEquals(List.of(new IdCampo(20)), diferenca.remover());
        assertEquals(List.of(30L), diferenca.alterar().stream().map(a -> a.idCampo().valor()).toList());
    }

    @Test
    @DisplayName("Mesma lista: diferença vazia")
    void mesmaLista() {
        var campos = List.of(estrutural(10, 1, 1), estrutural(20, 2, null));
        assertTrue(templateEstrutural(SituacaoTemplate.RASCUNHO, campos).substituirCampos(campos, AGORA)
                .diferenca().vazia());
    }

    @Test
    @DisplayName("Template variável: troca de ordem vira alteração; campo novo vira inclusão")
    void substituirNoVariavel() {
        var atual = new TemplateVariavel(TV1, new Nome("Var"), null, SituacaoTemplate.RASCUNHO, 0, CRIACAO,
                CRIACAO, List.of(variavel(1, 1), variavel(2, 2)));
        var diferenca = atual.substituirCampos(List.of(variavel(1, 2), variavel(2, 1), variavel(3, 3)), AGORA)
                .diferenca();
        assertEquals(2, diferenca.alterar().size());
        assertEquals(1, diferenca.incluir().size());
    }

    @Test
    @DisplayName("Associação estrutural: indexador aceitando nulo viola o invariante")
    void invarianteDoIndexador() {
        assertThrows(IllegalArgumentException.class, () -> new AssociacaoEstrutural(new IdCampo(1), new Ordem(1),
                true, new PosicaoIndexador(1), null));
    }

    private static AssociacaoVariavel variavel(long idCampo, int ordem) {
        return new AssociacaoVariavel(new IdCampo(idCampo), new Ordem(ordem), true, null);
    }

    private static List<String> parametros(java.util.function.Consumer<Validacao> validar) {
        var validacao = new Validacao();
        validar.accept(validacao);
        var erro = assertThrows(EntradaInvalidaException.class, validacao::confirmar);
        return erro.erros().stream().map(ErroValidacao::parametro).toList();
    }
}
