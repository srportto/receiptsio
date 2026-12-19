package br.com.srportto.gestaocomprovantescommand.domain.model.template;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.com.srportto.gestaocomprovantescommand.domain.model.campo.Campo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Nome;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Ordem;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.PosicaoIndexador;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.TipoDado;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Ambiguidade de nome na união dos templates (D5): dois idCampo diferentes com o mesmo nome, sem caixa. */
class NomesAmbiguosTest {

    static final OffsetDateTime CRIACAO = OffsetDateTime.parse("2026-11-01T10:00:00-03:00");

    static Campo campo(long id, String nome, TipoDado tipo) {
        return new Campo(new IdCampo(id), new Nome(nome), tipo, null, CRIACAO, CRIACAO);
    }

    static Map<IdCampo, Campo> mapa(Campo... campos) {
        var mapa = new java.util.LinkedHashMap<IdCampo, Campo>();
        for (Campo campo : campos) {
            mapa.put(campo.idCampo(), campo);
        }
        return mapa;
    }

    static TemplateEstrutural estrutural(long... idsCampos) {
        var associacoes = new java.util.ArrayList<AssociacaoEstrutural>();
        int ordem = 1;
        for (long id : idsCampos) {
            associacoes.add(new AssociacaoEstrutural(new IdCampo(id), new Ordem(ordem++), false,
                    ordem == 2 ? new PosicaoIndexador(1) : null, null));
        }
        return new TemplateEstrutural(new IdTemplate(UUID.randomUUID()), new Nome("Estrutura"), null,
                SituacaoTemplate.RASCUNHO, 0, CRIACAO, CRIACAO, associacoes);
    }

    static TemplateVariavel variavel(long... idsCampos) {
        var associacoes = new java.util.ArrayList<AssociacaoVariavel>();
        int ordem = 1;
        for (long id : idsCampos) {
            associacoes.add(new AssociacaoVariavel(new IdCampo(id), new Ordem(ordem++), true, null));
        }
        return new TemplateVariavel(new IdTemplate(UUID.randomUUID()), new Nome("Variável"), null,
                SituacaoTemplate.RASCUNHO, 0, CRIACAO, CRIACAO, associacoes);
    }

    @Test
    @DisplayName("mesmo nome com tipos diferentes no mesmo template: ambíguo")
    void mesmoTemplate() {
        var campos = mapa(campo(1, "codigo", TipoDado.TEXTO), campo(2, "codigo", TipoDado.INTEIRO));

        assertEquals(List.of("codigo"), NomesAmbiguos.de(estrutural(1, 2), variavel(), campos));
    }

    @Test
    @DisplayName("mesmo nome com tipos diferentes, um em cada template: ambíguo")
    void umEmCadaTemplate() {
        var campos = mapa(campo(1, "codigo", TipoDado.TEXTO), campo(2, "codigo", TipoDado.INTEIRO));

        assertEquals(List.of("codigo"), NomesAmbiguos.de(estrutural(1), variavel(2), campos));
    }

    @Test
    @DisplayName("diferença só de caixa (Codigo e codigo) é ambígua, e o nome sai em minúsculas")
    void diferencaSoDeCaixa() {
        var campos = mapa(campo(1, "Codigo", TipoDado.TEXTO), campo(2, "codigo", TipoDado.INTEIRO));

        assertEquals(List.of("codigo"), NomesAmbiguos.de(estrutural(1), variavel(2), campos));
    }

    @Test
    @DisplayName("o mesmo idCampo nos dois templates não é ambíguo")
    void mesmoCampoNosDoisTemplates() {
        var campos = mapa(campo(1, "data_hora_transacao", TipoDado.DATA_HORA));

        assertEquals(List.of(), NomesAmbiguos.de(estrutural(1), variavel(1), campos));
    }

    @Test
    @DisplayName("template nulo não causa erro e o outro template é considerado sozinho")
    void templateNulo() {
        var campos = mapa(campo(1, "codigo", TipoDado.TEXTO), campo(2, "codigo", TipoDado.INTEIRO));

        assertEquals(List.of(), NomesAmbiguos.de(null, null, campos));
        assertEquals(List.of(), NomesAmbiguos.de(estrutural(1), null, campos));
        assertEquals(List.of(), NomesAmbiguos.de(null, variavel(2), campos));
        assertEquals(List.of(), NomesAmbiguos.de(estrutural(), variavel(), campos));
    }

    @Test
    @DisplayName("dois nomes ambíguos saem ordenados, sem repetição")
    void doisNomesOrdenados() {
        var campos = mapa(
                campo(1, "valor", TipoDado.DECIMAL), campo(2, "valor", TipoDado.INTEIRO),
                campo(3, "Codigo", TipoDado.TEXTO), campo(4, "codigo", TipoDado.INTEIRO),
                campo(5, "conta", TipoDado.TEXTO));

        assertEquals(List.of("codigo", "valor"),
                NomesAmbiguos.de(estrutural(1, 3, 5), variavel(2, 4), campos));
    }
}
