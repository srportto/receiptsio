package br.com.srportto.gestaocomprovantescommand.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ModeloPublicadoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.PrecondicaoNaoAtendidaException;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.Modelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.ErroValidacao;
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

/** Pré-condições de {@code Modelo.publicar}: todas as violações juntas em 422, e modelo publicado em 409. */
class PublicacaoModeloTest {

    static final OffsetDateTime CRIACAO = OffsetDateTime.parse("2026-11-01T10:00:00-03:00");
    static final OffsetDateTime AGORA = OffsetDateTime.parse("2026-12-13T10:00:00-03:00");
    static final IdTemplate TE = new IdTemplate(UUID.randomUUID());
    static final IdTemplate TV = new IdTemplate(UUID.randomUUID());

    static Modelo modelo(SituacaoModelo situacao, IdTemplate estrutural, IdTemplate variavel) {
        return new Modelo(new ChaveModelo(new IdModelo("COMPPIX"), new Versao(4)), new Descricao("PIX v4"),
                situacao, estrutural, variavel, 7, CRIACAO, CRIACAO);
    }

    static AssociacaoEstrutural campo(long idCampo, int ordem, Integer indexador) {
        return new AssociacaoEstrutural(new IdCampo(idCampo), new Ordem(ordem), false,
                indexador == null ? null : new PosicaoIndexador(indexador), null);
    }

    static TemplateEstrutural estrutural(List<AssociacaoEstrutural> campos) {
        return new TemplateEstrutural(TE, new Nome("Estrutura PIX v4"), new Descricao("rascunho"),
                SituacaoTemplate.RASCUNHO, 2, CRIACAO, CRIACAO, campos);
    }

    static TemplateVariavel variavel() {
        return new TemplateVariavel(TV, new Nome("Variável PIX v4"), new Descricao("rascunho"),
                SituacaoTemplate.RASCUNHO, 2, CRIACAO, CRIACAO, List.of());
    }

    static List<ErroValidacao> errosDe(Runnable publicacao) {
        var erro = assertThrows(PrecondicaoNaoAtendidaException.class, publicacao::run);
        return erro.erros();
    }

    @Test
    @DisplayName("rascunho completo com indexador 1: publica e fica ATIVO, mantendo os templates e a versão de controle")
    void casoFeliz() {
        var rascunho = modelo(SituacaoModelo.RASCUNHO, TE, TV);

        Modelo publicado = rascunho.publicar(estrutural(List.of(campo(1, 1, 1))), variavel(), List.of(), AGORA);

        assertEquals(SituacaoModelo.ATIVO, publicado.situacao());
        assertEquals(TE, publicado.idTemplateEstrutural());
        assertEquals(TV, publicado.idTemplateVariavel());
        assertEquals(7, publicado.versaoControle());
        assertEquals(AGORA, publicado.dataHoraAtualizacao());
    }

    @Test
    @DisplayName("estrutural ausente (id nulo e template não encontrado) gera erro em idTemplateEstrutural")
    void estruturalAusente() {
        var rascunho = modelo(SituacaoModelo.RASCUNHO, null, TV);

        var erros = errosDe(() -> rascunho.publicar(null, variavel(), List.of(), AGORA));

        assertEquals(List.of(new ErroValidacao("idTemplateEstrutural", "template estrutural ausente")), erros);
    }

    @Test
    @DisplayName("variável ausente gera erro em idTemplateVariavel")
    void variavelAusente() {
        var rascunho = modelo(SituacaoModelo.RASCUNHO, TE, null);

        var erros = errosDe(() -> rascunho.publicar(estrutural(List.of(campo(1, 1, 1))), null, List.of(), AGORA));

        assertEquals(List.of(new ErroValidacao("idTemplateVariavel", "template variável ausente")), erros);
    }

    @Test
    @DisplayName("estrutural sem indexador na posição 1 gera erro em templateEstrutural.posicaoIndexador")
    void semIndexadorUm() {
        var rascunho = modelo(SituacaoModelo.RASCUNHO, TE, TV);

        var erros = errosDe(() -> rascunho.publicar(estrutural(List.of(campo(1, 1, 2))), variavel(), List.of(), AGORA));

        assertEquals(List.of(new ErroValidacao("templateEstrutural.posicaoIndexador",
                "template estrutural sem campo na posição de indexador 1")), erros);
    }

    @Test
    @DisplayName("rascunho sem templates: estrutural e variável ausentes são reportados juntos (dois erros)")
    void semTemplatesDoisErros() {
        var rascunho = modelo(SituacaoModelo.RASCUNHO, null, null);

        var erros = errosDe(() -> rascunho.publicar(null, null, List.of(), AGORA));

        assertEquals(List.of("idTemplateEstrutural", "idTemplateVariavel"),
                erros.stream().map(ErroValidacao::parametro).toList());
    }

    @Test
    @DisplayName("variável ausente e estrutural sem indexador 1 são reportados juntos, na ordem dos campos")
    void variavelAusenteEIndexadorJuntos() {
        var rascunho = modelo(SituacaoModelo.RASCUNHO, TE, null);

        var erros = errosDe(() -> rascunho.publicar(estrutural(List.of(campo(1, 1, 3))), null, List.of(), AGORA));

        assertEquals(List.of("idTemplateVariavel", "templateEstrutural.posicaoIndexador"),
                erros.stream().map(ErroValidacao::parametro).toList());
    }

    @ParameterizedTest(name = "modelo {0} não publica: 409")
    @EnumSource(value = SituacaoModelo.class, names = {"ATIVO", "INATIVO"})
    @DisplayName("modelo ATIVO ou INATIVO recusa a publicação com 409")
    void modeloPublicadoRecusado(SituacaoModelo situacao) {
        var publicado = modelo(situacao, TE, TV);

        assertThrows(ModeloPublicadoException.class,
                () -> publicado.publicar(estrutural(List.of(campo(1, 1, 1))), variavel(), List.of(), AGORA));
    }

    @Test
    @DisplayName("a publicação não altera o modelo original (imutabilidade do record)")
    void naoAlteraOriginal() {
        var rascunho = modelo(SituacaoModelo.RASCUNHO, TE, TV);

        rascunho.publicar(estrutural(List.of(campo(1, 1, 1))), variavel(), List.of(), AGORA);

        assertEquals(SituacaoModelo.RASCUNHO, rascunho.situacao());
    }

    @Test
    @DisplayName("nome de campo ambíguo na união dos templates gera erro em templates.nomeCampo com o nome na mensagem")
    void nomeAmbiguo() {
        var rascunho = modelo(SituacaoModelo.RASCUNHO, TE, TV);

        var erros = errosDe(() -> rascunho.publicar(estrutural(List.of(campo(1, 1, 1))), variavel(),
                List.of("codigo"), AGORA));

        assertEquals(List.of(new ErroValidacao("templates.nomeCampo",
                "campos diferentes com o mesmo nome: codigo")), erros);
    }

    @Test
    @DisplayName("vários nomes ambíguos saem na mesma mensagem, separados por vírgula")
    void variosNomesAmbiguos() {
        var rascunho = modelo(SituacaoModelo.RASCUNHO, TE, TV);

        var erros = errosDe(() -> rascunho.publicar(estrutural(List.of(campo(1, 1, 1))), variavel(),
                List.of("codigo", "valor"), AGORA));

        assertEquals(List.of(new ErroValidacao("templates.nomeCampo",
                "campos diferentes com o mesmo nome: codigo, valor")), erros);
    }

    @Test
    @DisplayName("ambiguidade mais falta de indexador 1 são dois erros, na mesma resposta")
    void ambiguidadeEIndexadorJuntos() {
        var rascunho = modelo(SituacaoModelo.RASCUNHO, TE, TV);

        var erros = errosDe(() -> rascunho.publicar(estrutural(List.of(campo(1, 1, 2))), variavel(),
                List.of("codigo"), AGORA));

        assertEquals(List.of("templateEstrutural.posicaoIndexador", "templates.nomeCampo"),
                erros.stream().map(ErroValidacao::parametro).toList());
    }
}
