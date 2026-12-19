package br.com.srportto.gestaocomprovantescommand.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.domain.model.campo.Campo;
import br.com.srportto.gestaocomprovantescommand.domain.model.comprovante.ComposicaoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Nome;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Ordem;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.PosicaoIndexador;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.TipoDado;
import java.math.BigInteger;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Composição do modelo para emissão de comprovante: validação de {@code valores} contra os templates (task 4.2) e
 * desnormalização dos indexadores na forma de texto (task 4.1, design D3).
 */
class ComposicaoModeloTest {

    private static final OffsetDateTime AGORA = OffsetDateTime.parse("2026-11-01T10:00:00-03:00");

    // ------------------------------------------------------------ 4.1 — indexadores desnormalizados

    @Test
    @DisplayName("Indexadores: só as posições do template estrutural, com o valor na forma de texto")
    void indexadoresApenasPosicoesDoTemplate() {
        var campos = camposDe(
                campo(1, "numero_lote", TipoDado.INTEIRO),
                campo(2, "cpf_pagador", TipoDado.TEXTO),
                campo(3, "valor", TipoDado.DECIMAL),
                campo(4, "motivo_pagamento", TipoDado.TEXTO));
        var estrutural = templateEstrutural(
                assocEstrutural(1, 1, new PosicaoIndexador(1)),
                assocEstrutural(2, 2, new PosicaoIndexador(3)),
                assocEstrutural(3, 3, null));
        var variavel = templateVariavel(assocVariavel(4, 1, true));
        var composicao = ComposicaoModelo.de(estrutural, variavel, campos);

        var valores = new LinkedHashMap<String, Object>();
        valores.put("numero_lote", 42);
        valores.put("cpf_pagador", "ABC");
        valores.put("valor", "150.00");
        valores.put("motivo_pagamento", "Pagamento de teste");
        var validacao = new Validacao();
        composicao.aceitar(validacao, valores);
        validacao.confirmar();

        // apenas as chaves "1" e "3"; o campo sem índice não aparece
        assertEquals(Map.of("1", "42", "3", "ABC"), composicao.indexadores(valores));
        assertEquals(List.of("1", "3"), List.copyOf(composicao.indexadores(valores).keySet()).stream()
                .sorted().toList());
    }

    @Test
    @DisplayName("Cada tipo de dado vira texto na forma acordada (D3/Q1)")
    void indexadoresPorTipoDeDado() {
        var campos = camposDe(
                campo(1, "inteiro", TipoDado.INTEIRO),
                campo(2, "booleano", TipoDado.BOOLEANO),
                campo(3, "decimal", TipoDado.DECIMAL),
                campo(4, "data", TipoDado.DATA),
                campo(5, "uuid", TipoDado.UUID));
        var estrutural = templateEstrutural(
                assocEstrutural(1, 1, new PosicaoIndexador(1)),
                assocEstrutural(2, 2, new PosicaoIndexador(2)),
                assocEstrutural(3, 3, new PosicaoIndexador(3)),
                assocEstrutural(4, 4, new PosicaoIndexador(4)),
                assocEstrutural(5, 5, new PosicaoIndexador(5)));
        var composicao = ComposicaoModelo.de(estrutural, templateVariavel(List.of()), campos);

        var valores = new LinkedHashMap<String, Object>();
        valores.put("inteiro", 42);
        valores.put("booleano", true);
        valores.put("decimal", "150.00");
        valores.put("data", "2026-12-19");
        valores.put("uuid", "019ac9a0-0000-7000-8000-0000000000c3");
        var validacao = new Validacao();
        composicao.aceitar(validacao, valores);
        validacao.confirmar();

        assertEquals(Map.of(
                "1", "42",
                "2", "true",
                "3", "150.00",
                "4", "2026-12-19",
                "5", "019ac9a0-0000-7000-8000-0000000000c3"), composicao.indexadores(valores));

        // booleano falso também vira texto
        valores.put("booleano", false);
        assertEquals("false", composicao.indexadores(valores).get("2"));
    }

    // ------------------------------------------------------------ 4.2 — validação de valores

    @Test
    @DisplayName("Campo desconhecido na composição gera erro apontando o campo")
    void campoDesconhecido() {
        var composicao = composicaoSimples();
        var valores = mapaDe("valor", "150.00", "cpf_pagador", "ABC", "campo_inexistente", "x");
        var validacao = new Validacao();
        composicao.aceitar(validacao, valores);

        var erros = validacao.erros();
        assertEquals(1, erros.size());
        assertEquals("valores.campo_inexistente", erros.get(0).parametro());
    }

    @Test
    @DisplayName("Campo obrigatório ausente (aceitaNuloVazio = false) gera erro")
    void obrigatorioAusente() {
        var composicao = composicaoSimples();
        var valores = mapaDe("cpf_pagador", "ABC");
        var validacao = new Validacao();
        composicao.aceitar(validacao, valores);

        var erros = validacao.erros();
        assertEquals(1, erros.size());
        assertEquals("valores.valor", erros.get(0).parametro());
        assertTrue(erros.get(0).mensagem().contains("obrigatório"));
    }

    @Test
    @DisplayName("Nulo em campo obrigatório gera erro; em campo opcional é aceito e preservado")
    void nuloEmObrigatorioEEmOpcional() {
        var campos = camposDe(
                campo(1, "valor", TipoDado.DECIMAL),
                campo(2, "motivo", TipoDado.TEXTO));
        var composicao = ComposicaoModelo.de(
                templateEstrutural(assocEstrutural(1, 1, null)),
                templateVariavel(assocVariavel(2, 1, true)), campos);

        var obrigatorioNulo = new LinkedHashMap<String, Object>();
        obrigatorioNulo.put("valor", null);
        obrigatorioNulo.put("motivo", "x");
        var validacao1 = new Validacao();
        composicao.aceitar(validacao1, obrigatorioNulo);
        assertEquals(1, validacao1.erros().size());
        assertEquals("valores.valor", validacao1.erros().get(0).parametro());

        var opcionalNulo = new LinkedHashMap<String, Object>();
        opcionalNulo.put("valor", "10.00");
        opcionalNulo.put("motivo", null);
        var validacao2 = new Validacao();
        var aceitos = composicao.aceitar(validacao2, opcionalNulo);
        validacao2.confirmar();
        assertTrue(aceitos.containsKey("motivo"));
        assertNull(aceitos.get("motivo"));
    }

    @Test
    @DisplayName("Tipo incompatível com o tipoDado gera erro identificando campo e tipo esperado")
    void tipoIncompativel() {
        var campos = camposDe(
                campo(1, "inteiro", TipoDado.INTEIRO),
                campo(2, "decimal", TipoDado.DECIMAL),
                campo(3, "booleano", TipoDado.BOOLEANO),
                campo(4, "texto", TipoDado.TEXTO));
        var composicao = ComposicaoModelo.de(
                templateEstrutural(
                        assocEstrutural(1, 1, null),
                        assocEstrutural(2, 2, null),
                        assocEstrutural(3, 3, null),
                        assocEstrutural(4, 4, null)),
                templateVariavel(List.of()), campos);

        // texto onde se espera inteiro
        var validacao = new Validacao();
        composicao.aceitar(validacao, mapaDe("inteiro", "abc", "decimal", "1.0", "booleano", true, "texto", "ok"));
        assertEquals(1, validacao.erros().size());
        assertEquals("valores.inteiro", validacao.erros().get(0).parametro());
        assertTrue(validacao.erros().get(0).mensagem().contains("inteiro"));

        // número não integral onde se espera inteiro
        var validacao2 = new Validacao();
        composicao.aceitar(validacao2, mapaDe("inteiro", 1.5, "decimal", "1.0", "booleano", true, "texto", "ok"));
        assertEquals(1, validacao2.erros().size());
        assertEquals("valores.inteiro", validacao2.erros().get(0).parametro());

        // número onde se espera texto (DECIMAL é texto na fio do contrato, Q1)
        var validacao3 = new Validacao();
        composicao.aceitar(validacao3, mapaDe("inteiro", 7, "decimal", 1.0, "booleano", true, "texto", "ok"));
        assertEquals(1, validacao3.erros().size());
        assertEquals("valores.decimal", validacao3.erros().get(0).parametro());

        // texto onde se espera booleano
        var validacao4 = new Validacao();
        composicao.aceitar(validacao4, mapaDe("inteiro", 7, "decimal", "1.0", "booleano", "sim", "texto", "ok"));
        assertEquals(1, validacao4.erros().size());
        assertEquals("valores.booleano", validacao4.erros().get(0).parametro());
    }

    @Test
    @DisplayName("Campo indexador com valor vazio ou em branco gera erro")
    void indexadorVazio() {
        var composicao = composicaoSimples();
        var vazio = new Validacao();
        composicao.aceitar(vazio, mapaDe("valor", "10.00", "cpf_pagador", ""));
        assertEquals(1, vazio.erros().size());
        assertEquals("valores.cpf_pagador", vazio.erros().get(0).parametro());

        var branco = new Validacao();
        composicao.aceitar(branco, mapaDe("valor", "10.00", "cpf_pagador", "   "));
        assertEquals(1, branco.erros().size());
        assertEquals("valores.cpf_pagador", branco.erros().get(0).parametro());
    }

    @Test
    @DisplayName("Várias violações de uma vez voltam todas em errors[]")
    void variosErrosJuntos() {
        var composicao = composicaoSimples();
        var valores = mapaDe("campo_inexistente", "x", "cpf_pagador", "  ");
        var validacao = new Validacao();
        composicao.aceitar(validacao, valores);

        var parametros = validacao.erros().stream().map(e -> e.parametro()).toList();
        // campo desconhecido + obrigatório ausente (valor) + indexador em branco
        assertEquals(3, validacao.erros().size());
        assertTrue(parametros.contains("valores.campo_inexistente"));
        assertTrue(parametros.contains("valores.valor"));
        assertTrue(parametros.contains("valores.cpf_pagador"));
    }

    @Test
    @DisplayName("Valores válidos passam sem erro e o mapa aceito preserva a forma de emissão")
    void valoresValidos() {
        var composicao = composicaoSimples();
        var valores = mapaDe("valor", "150.00", "cpf_pagador", "ABC");
        var validacao = new Validacao();
        var aceitos = composicao.aceitar(validacao, valores);
        validacao.confirmar();
        assertEquals(Map.of("valor", "150.00", "cpf_pagador", "ABC"), aceitos);
        assertFalse(validacao.erros().stream().findAny().isPresent());
    }

    @Test
    @DisplayName("Campo nos dois templates: a associação estrutural governa a obrigatoriedade")
    void governanteEstrutural() {
        var campos = camposDe(
                campo(1, "data_hora_transacao", TipoDado.DATA_HORA),
                campo(2, "motivo_pagamento", TipoDado.TEXTO));
        // estrutural exige (aceitaNuloVazio = false); variável aceita nulo
        var composicao = ComposicaoModelo.de(
                templateEstrutural(assocEstrutural(1, 1, null)),
                templateVariavel(assocVariavel(1, 1, true), assocVariavel(2, 2, true)), campos);

        var validacao = new Validacao();
        composicao.aceitar(validacao, mapaDe("motivo_pagamento", "x"));
        assertEquals(1, validacao.erros().size());
        assertEquals("valores.data_hora_transacao", validacao.erros().get(0).parametro());

        var comValor = new Validacao();
        composicao.aceitar(comValor, mapaDe("data_hora_transacao", "2026-12-19T14:30:05-03:00",
                "motivo_pagamento", "x"));
        comValor.confirmar();
    }

    // ------------------------------------------------------------ formato por tipoDado (D1) e vazio (D2/D3)

    @Test
    @DisplayName("INTEIRO aceita ±(2^53 − 1) e recusa um valor além da faixa, em Long ou BigInteger (Q1)")
    void inteiroNaFaixa() {
        var composicao = composicaoDeUm(TipoDado.INTEIRO, true);
        assertEquals(List.of(), errosDe(composicao, 9007199254740991L));
        assertEquals(List.of(), errosDe(composicao, -9007199254740991L));
        assertEquals(1, errosDe(composicao, 9007199254740992L).size());
        assertEquals(1, errosDe(composicao, new BigInteger("9223372036854775808")).size());
    }

    @Test
    @DisplayName("DECIMAL recusa expoente, sinal +, zero à esquerda e vírgula decimal")
    void decimalEstrito() {
        var composicao = composicaoDeUm(TipoDado.DECIMAL, true);
        assertEquals(1, errosDe(composicao, "1e3").size());
        assertEquals(1, errosDe(composicao, "+1").size());
        assertEquals(1, errosDe(composicao, "007").size());
        assertEquals(1, errosDe(composicao, "1,5").size());
    }

    @Test
    @DisplayName("DATA recusa uma data que não existe no calendário")
    void dataInexistente() {
        var composicao = composicaoDeUm(TipoDado.DATA, true);
        assertEquals(1, errosDe(composicao, "2026-02-30").size());
    }

    @Test
    @DisplayName("DATA_HORA recusa valor sem fuso")
    void dataHoraSemFuso() {
        var composicao = composicaoDeUm(TipoDado.DATA_HORA, true);
        assertEquals(1, errosDe(composicao, "2026-12-19T10:30:00").size());
    }

    @Test
    @DisplayName("UUID recusa texto que não tem a forma 8-4-4-4-12")
    void uuidNaForma() {
        var composicao = composicaoDeUm(TipoDado.UUID, true);
        assertEquals(1, errosDe(composicao, "1-1-1-1-1").size());
    }

    @Test
    @DisplayName("Opcional: vazio vale só para TEXTO; nos demais tipos cai em formato inválido")
    void vazioEmOpcional() {
        assertEquals(List.of(), errosDe(composicaoDeUm(TipoDado.TEXTO, false), ""));
        assertEquals(1, errosDe(composicaoDeUm(TipoDado.INTEIRO, false), "").size());
        assertEquals(1, errosDe(composicaoDeUm(TipoDado.DECIMAL, false), "").size());
    }

    @Test
    @DisplayName("Obrigatório vazio ou só de espaços responde 'é obrigatório' em qualquer tipo")
    void obrigatorioVazioDeQualquerTipo() {
        for (TipoDado tipo : List.of(TipoDado.TEXTO, TipoDado.DECIMAL, TipoDado.UUID)) {
            var composicao = composicaoDeUm(tipo, true);
            assertEquals(List.of("é obrigatório"), errosDe(composicao, ""), tipo.toString());
            assertEquals(List.of("é obrigatório"), errosDe(composicao, "  "), tipo.toString());
        }
    }

    @Test
    @DisplayName("Texto com U+0000 ou surrogate sem par é recusado; emoji e quebra de linha são aceitos")
    void textoNaoArmazenavel() {
        String mensagem = "contém caractere que não pode ser armazenado (nulo ou Unicode inválido)";
        var texto = composicaoDeUm(TipoDado.TEXTO, true);
        assertEquals(List.of(mensagem), errosDe(texto, "a\0b"));
        assertEquals(List.of(mensagem), errosDe(texto, "a\uD800b"));
        assertEquals(List.of(mensagem), errosDe(texto, "a\uDC00"));
        // o nulo é recusado antes do formato, em qualquer tipo
        assertEquals(List.of(mensagem), errosDe(composicaoDeUm(TipoDado.DECIMAL, true), "1\0"));
        // quebra de linha e emoji (par de surrogates válido) são texto legítimo
        assertEquals(List.of(), errosDe(texto, "linha 1\nlinha 2"));
        assertEquals(List.of(), errosDe(texto, "ok \uD83D\uDE00"));
    }

    // ------------------------------------------------------------ auxiliares de montagem

    /** Composição de um único campo {@code valor}, obrigatório (estrutural) ou opcional (variável). */
    private static ComposicaoModelo composicaoDeUm(TipoDado tipo, boolean obrigatorio) {
        var campos = camposDe(campo(1, "valor", tipo));
        if (obrigatorio) {
            return ComposicaoModelo.de(templateEstrutural(assocEstrutural(1, 1, null)),
                    templateVariavel(List.of()), campos);
        }
        return ComposicaoModelo.de(templateEstrutural(List.of()),
                templateVariavel(assocVariavel(1, 1, true)), campos);
    }

    /** Mensagens de erro de um único valor {@code valor} aceito pela composição. */
    private static List<String> errosDe(ComposicaoModelo composicao, Object valor) {
        var validacao = new Validacao();
        composicao.aceitar(validacao, mapaDe("valor", valor));
        return validacao.erros().stream().map(erro -> erro.mensagem()).toList();
    }

    /** Composição mínima: valor DECIMAL obrigatório sem índice + cpf_pagador TEXTO obrigatório indexador na posição 1. */
    private ComposicaoModelo composicaoSimples() {
        var campos = camposDe(campo(1, "valor", TipoDado.DECIMAL), campo(2, "cpf_pagador", TipoDado.TEXTO));
        return ComposicaoModelo.de(
                templateEstrutural(
                        assocEstrutural(1, 1, null),
                        assocEstrutural(2, 2, new PosicaoIndexador(1))),
                templateVariavel(List.of()), campos);
    }

    private static Campo campo(long id, String nome, TipoDado tipo) {
        return new Campo(new IdCampo(id), new Nome(nome), tipo, null, AGORA, AGORA);
    }

    private static Map<IdCampo, Campo> camposDe(Campo... campos) {
        var mapa = new LinkedHashMap<IdCampo, Campo>();
        for (Campo campo : campos) {
            mapa.put(campo.idCampo(), campo);
        }
        return mapa;
    }

    // no seed real todo campo estrutural é obrigatório (aceitaNuloVazio = false); indexador nunca aceita nulo
    private static AssociacaoEstrutural assocEstrutural(long idCampo, int ordem, PosicaoIndexador indice) {
        return new AssociacaoEstrutural(new IdCampo(idCampo), new Ordem(ordem), false, indice, null);
    }

    private static AssociacaoVariavel assocVariavel(long idCampo, int ordem, boolean aceitaNuloVazio) {
        return new AssociacaoVariavel(new IdCampo(idCampo), new Ordem(ordem), aceitaNuloVazio, null);
    }

    private static TemplateEstrutural templateEstrutural(AssociacaoEstrutural... campos) {
        return templateEstrutural(List.of(campos));
    }

    private static TemplateEstrutural templateEstrutural(List<AssociacaoEstrutural> campos) {
        return new TemplateEstrutural(new IdTemplate(UUID.randomUUID()), new Nome("Estrutura"), null,
                SituacaoTemplate.PUBLICADO, 1, AGORA, AGORA, campos);
    }

    private static TemplateVariavel templateVariavel(AssociacaoVariavel... campos) {
        return templateVariavel(List.of(campos));
    }

    private static TemplateVariavel templateVariavel(List<AssociacaoVariavel> campos) {
        return new TemplateVariavel(new IdTemplate(UUID.randomUUID()), new Nome("Variáveis"), null,
                SituacaoTemplate.PUBLICADO, 1, AGORA, AGORA, campos);
    }

    private static Map<String, Object> mapaDe(Object... chavesEValores) {
        var mapa = new LinkedHashMap<String, Object>();
        for (int i = 0; i < chavesEValores.length; i += 2) {
            mapa.put((String) chavesEValores[i], chavesEValores[i + 1]);
        }
        return mapa;
    }
}