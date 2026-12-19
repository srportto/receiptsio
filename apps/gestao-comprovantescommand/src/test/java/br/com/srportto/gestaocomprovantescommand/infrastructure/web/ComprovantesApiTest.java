package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.infrastructure.persistence.Admin;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * POST /comprovantes, ponta a ponta: emissão a partir do COMPPIX v2 (ATIVO) do seed, pré-condições do modelo
 * (404/409), validação acumulada dos valores (400), idempotência (replay e 422) e limites de requisição
 * (413/415). Cada comprovante gravado é removido no fim do teste; a role de escrita nem tem SELECT na tabela,
 * então a conferência no banco é feita pela conexão de superusuário do {@link Admin}.
 */
class ComprovantesApiTest extends ApiTest {

    /** Corpo mínimo do COMPPIX v2: os nove campos estruturais são obrigatórios (aceitaNuloVazio = false). */
    private static String corpoMinimo(String idTransacao) {
        return "{\"idModelo\":\"COMPPIX\",\"versao\":2,\"valores\":{"
                + "\"id_transacao\":\"" + idTransacao + "\","
                + "\"chave_pix_recebedor\":\"fulano@exemplo.com\","
                + "\"data_hora_transacao\":\"2026-12-19T10:30:00-03:00\","
                + "\"cpf_pagador\":\"12345678909\","
                + "\"valor\":\"12.34\","
                + "\"status_liquidacao\":\"LIQUIDADO\","
                + "\"instituicao_pagador\":\"Banco Exemplo\","
                + "\"instituicao_recebedor\":\"Banco Destino\","
                + "\"canal_pagamento\":\"APP\"}}";
    }

    private static long comprovantesDe(String idTransacao) {
        return Admin.numero("SELECT count(*) FROM comprovantes.comprovante WHERE valores ->> 'id_transacao' = ?",
                idTransacao);
    }

    private static long chavesDe(String chave) {
        return Admin.numero("SELECT count(*) FROM catalogo.chave_idempotencia WHERE rota = ? AND chave = ?",
                "POST /comprovantes", chave);
    }

    private static void apagarPorIdTransacao(String idTransacao) {
        Admin.executar("DELETE FROM comprovantes.comprovante WHERE valores ->> 'id_transacao' = ?", idTransacao);
    }

    @Test
    @DisplayName("Emissão do COMPPIX v2: 201 com Location, corpo ComprovanteEmitido e indexadores como texto")
    void emiteComprovante() {
        String idTransacao = UUID.randomUUID().toString();
        try {
            var resposta = api.post("/comprovantes", corpoMinimo(idTransacao), comChave()).status(201)
                    .cumpreContrato("ComprovanteEmitido");
            var corpo = resposta.json();
            String id = corpo.get("idComprovante").asString();
            assertEquals("/comprovantes/" + id, resposta.cabecalho("Location"));
            assertEquals("COMPPIX", corpo.get("idModelo").asString());
            assertEquals(2, corpo.get("versao").asInt());
            assertEquals(idTransacao, corpo.get("valores").get("id_transacao").asString());
            // DECIMAL volta como texto e INTEIRO como número (forma de comunicação do contrato)
            assertEquals("12.34", corpo.get("valores").get("valor").asString());
            // indexadores: posição como chave e valor SEMPRE texto (design D3)
            assertEquals(idTransacao, corpo.get("indexadores").get("1").asString());
            assertEquals("fulano@exemplo.com", corpo.get("indexadores").get("2").asString());
            assertFalse(corpo.get("dataHoraEmissao").asString().isBlank());

            // o que de fato foi gravado no banco
            assertEquals(1L, comprovantesDe(idTransacao));
            assertEquals("string", Admin.valor(
                    "SELECT jsonb_typeof(indexadores -> '1') FROM comprovantes.comprovante"
                            + " WHERE valores ->> 'id_transacao' = ?", idTransacao));
        } finally {
            apagarPorIdTransacao(idTransacao);
        }
    }

    @Test
    @DisplayName("null em campo opcional é aceito e devolvido; null em campo obrigatório é 400")
    void nulos() {
        String idTransacao = UUID.randomUUID().toString();
        String comOpcionaisNulos = corpoMinimo(idTransacao)
                .replace("\"canal_pagamento\":\"APP\"",
                        "\"canal_pagamento\":\"APP\",\"numero_lote\":null,\"motivo_pagamento\":null");
        try {
            var resposta = api.post("/comprovantes", comOpcionaisNulos, comChave()).status(201)
                    .cumpreContrato("ComprovanteEmitido");
            var valores = resposta.json().get("valores");
            assertTrue(valores.get("numero_lote").isNull());
            assertTrue(valores.get("motivo_pagamento").isNull());
            assertEquals(1L, comprovantesDe(idTransacao));
        } finally {
            apagarPorIdTransacao(idTransacao);
        }

        // obrigatório nulo é recusa (o contrato só aceita null com aceitaNuloVazio = true)
        String outra = UUID.randomUUID().toString();
        String comNuloEmObrigatorio = corpoMinimo(outra).replace("\"valor\":\"12.34\"", "\"valor\":null");
        assertEquals(List.of("valores.valor"), api.post("/comprovantes", comNuloEmObrigatorio, comChave())
                .status(400).cumpreContrato("ProblemDetails").parametros());
        assertEquals(0L, comprovantesDe(outra));
    }

    @Test
    @DisplayName("Par (idModelo, versao) inexistente: 404 sem detalhe interno")
    void modeloInexistente() {
        String corpo = corpoMinimo(UUID.randomUUID().toString()).replace("\"versao\":2", "\"versao\":999");
        api.post("/comprovantes", corpo, comChave()).status(404)
                .cumpreContrato("ProblemDetails").semDetalhesInternos();
    }

    @Test
    @DisplayName("Modelo fora de ATIVO (v1 INATIVO, v3 RASCUNHO): 409 e nada é gravado, nem a chave de idempotência")
    void modeloNaoAtivo() {
        for (int versao : List.of(1, 3)) {
            String idTransacao = UUID.randomUUID().toString();
            String chave = comChave().values().iterator().next();
            String corpo = corpoMinimo(idTransacao).replace("\"versao\":2", "\"versao\":" + versao);
            api.post("/comprovantes", corpo, Map.of("Idempotency-Key", chave)).status(409)
                    .cumpreContrato("ProblemDetails");
            assertEquals(0L, comprovantesDe(idTransacao));
            // o erro de negócio desfez a transação inteira: a reserva da chave também (design D8)
            assertEquals(0L, chavesDe(chave));
        }
    }

    @Test
    @DisplayName("Valores inválidos: um único 400 com TODOS os erros na ordem (desconhecido, template, tipo)")
    void errosAcumulados() {
        String idTransacao = UUID.randomUUID().toString();
        String corpo = corpoMinimo(idTransacao)
                // indexador em branco (chave_pix_recebedor é o indexador 2)
                .replace("\"chave_pix_recebedor\":\"fulano@exemplo.com\"", "\"chave_pix_recebedor\":\"   \"")
                // obrigatório ausente
                .replace(",\"status_liquidacao\":\"LIQUIDADO\"", "")
                // tipo errado: INTEIRO espera número, não texto
                .replace("\"canal_pagamento\":\"APP\"", "\"canal_pagamento\":\"APP\",\"numero_lote\":\"sete\"")
                // campo fora da composição do modelo
                .replace("}}", ",\"campo_inexistente\":\"x\"}}");
        var resposta = api.post("/comprovantes", corpo, comChave()).status(400)
                .cumpreContrato("ProblemDetails");
        // desconhecidos primeiro; depois a ordem dos templates (estrutural e depois variável)
        assertEquals(List.of("valores.campo_inexistente", "valores.chave_pix_recebedor",
                "valores.status_liquidacao", "valores.numero_lote"), resposta.parametros());
        assertEquals(0L, comprovantesDe(idTransacao));
    }

    @Test
    @DisplayName("Entrada estrita: snake_case e propriedade fora do contrato (inclusive a do modelo) são 400")
    void entradaEstrita() {
        String snakeCase = corpoMinimo(UUID.randomUUID().toString()).replace("\"idModelo\":", "\"id_modelo\":");
        assertTrue(api.post("/comprovantes", snakeCase, comChave()).status(400)
                .cumpreContrato("ProblemDetails").parametros().contains("id_modelo"));

        // a situação do modelo nunca vem no corpo da requisição: é propriedade desconhecida
        String comSituacao = corpoMinimo(UUID.randomUUID().toString())
                .replace("\"versao\":2", "\"versao\":2,\"situacao\":\"ATIVO\"");
        assertTrue(api.post("/comprovantes", comSituacao, comChave()).status(400)
                .cumpreContrato("ProblemDetails").parametros().contains("situacao"));
    }

    @Test
    @DisplayName("Idempotência: mesma chave e mesmo corpo devolvem a mesma resposta (um comprovante); corpo diferente: 422")
    void idempotencia() {
        String idTransacao = UUID.randomUUID().toString();
        var chave = comChave();
        try {
            var primeira = api.post("/comprovantes", corpoMinimo(idTransacao), chave).status(201);
            // mesmo corpo com espaços diferentes: o hash é do corpo canônico, não do texto bruto
            var repetida = api.post("/comprovantes", corpoMinimo(idTransacao).replace(",", ", "), chave).status(201);
            assertEquals(primeira.corpo(), repetida.corpo());
            assertEquals(primeira.cabecalho("Location"), repetida.cabecalho("Location"));
            assertEquals(1L, comprovantesDe(idTransacao));

            String outraTransacao = UUID.randomUUID().toString();
            api.post("/comprovantes", corpoMinimo(outraTransacao), chave).status(422)
                    .cumpreContrato("ProblemDetails");
            assertEquals(0L, comprovantesDe(outraTransacao));
        } finally {
            apagarPorIdTransacao(idTransacao);
        }
    }

    @Test
    @DisplayName("Sem ou com Idempotency-Key fora do padrão: 400 apontando o header")
    void chaveIdempotencia() {
        assertEquals(List.of("Idempotency-Key"), api.post("/comprovantes",
                corpoMinimo(UUID.randomUUID().toString()), Map.of()).status(400)
                .cumpreContrato("ProblemDetails").parametros());
        assertEquals(List.of("Idempotency-Key"), api.post("/comprovantes",
                corpoMinimo(UUID.randomUUID().toString()), Map.of("Idempotency-Key", "chave inválida!")).status(400)
                .cumpreContrato("ProblemDetails").parametros());
    }

    @Test
    @DisplayName("Corpo acima do limite (64 KB): 413 antes de qualquer processamento")
    void corpoExcedido() {
        String corpo = corpoMinimo(UUID.randomUUID().toString())
                .replace("\"canal_pagamento\":\"APP\"",
                        "\"canal_pagamento\":\"APP\",\"motivo_pagamento\":\"" + "a".repeat(70_000) + "\"");
        api.post("/comprovantes", corpo, comChave()).status(413).cumpreContrato("ProblemDetails");
    }

    /** Valores do COMPPIX v2 como JSON bruto por campo, para trocar um campo sem perder os outros. */
    private static Map<String, String> valoresBase(String idTransacao) {
        var valores = new LinkedHashMap<String, String>();
        valores.put("id_transacao", "\"" + idTransacao + "\"");
        valores.put("chave_pix_recebedor", "\"fulano@exemplo.com\"");
        valores.put("data_hora_transacao", "\"2026-12-19T10:30:00-03:00\"");
        valores.put("cpf_pagador", "\"12345678909\"");
        valores.put("valor", "\"12.34\"");
        valores.put("status_liquidacao", "\"LIQUIDADO\"");
        valores.put("instituicao_pagador", "\"Banco Exemplo\"");
        valores.put("instituicao_recebedor", "\"Banco Destino\"");
        valores.put("canal_pagamento", "\"APP\"");
        return valores;
    }

    private static String corpoComValores(Map<String, String> valores) {
        return "{\"idModelo\":\"COMPPIX\",\"versao\":2,\"valores\":{"
                + valores.entrySet().stream()
                        .map(entrada -> "\"" + entrada.getKey() + "\":" + entrada.getValue())
                        .collect(Collectors.joining(","))
                + "}}";
    }

    private static long comprovantesComChave(String chavePix) {
        return Admin.numero("SELECT count(*) FROM comprovantes.comprovante WHERE valores ->> 'chave_pix_recebedor' = ?",
                chavePix);
    }

    /** Campo e valor JSON bruto. Escapes de controle e de surrogate vão como texto JSON (\\u0000), não como caractere. */
    static Stream<Arguments> valoresInvalidos() {
        return Stream.of(
                Arguments.of("numero_lote", "9223372036854775808"),
                Arguments.of("numero_lote", "9007199254740992"),
                Arguments.of("valor", "\"abc\""),
                Arguments.of("valor", "\"\""),
                Arguments.of("valor", "\"1,5\""),
                Arguments.of("data_hora_transacao", "\"ontem\""),
                Arguments.of("data_hora_transacao", "\"2026-12-19T10:30:00\""),
                Arguments.of("id_transacao", "\"nao-uuid\""),
                Arguments.of("cpf_pagador", "\"\""),
                Arguments.of("cpf_pagador", "\"  \""),
                Arguments.of("cpf_pagador", "\"a\\u0000b\""),
                Arguments.of("cpf_pagador", "\"a\\ud800b\""),
                Arguments.of("desconto_aplicado", "\"\""));
    }

    @ParameterizedTest(name = "{0} = {1} responde 400 sem gravar e sem consumir a chave")
    @MethodSource("valoresInvalidos")
    @DisplayName("Valor inválido: 400 com o parâmetro certo, nada gravado e a Idempotency-Key continua livre")
    void valorInvalidoNaoGravaNemConsomeChave(String campo, String json) {
        String chavePix = "pix-" + UUID.randomUUID();
        var valores = valoresBase(UUID.randomUUID().toString());
        valores.put("chave_pix_recebedor", "\"" + chavePix + "\"");
        valores.put(campo, json);
        String chave = UUID.randomUUID().toString();

        var resposta = api.post("/comprovantes", corpoComValores(valores), Map.of("Idempotency-Key", chave))
                .status(400).cumpreContrato("ProblemDetails");

        assertEquals(List.of("valores." + campo), resposta.parametros());
        assertEquals(0L, comprovantesComChave(chavePix));
        assertEquals(0L, chavesDe(chave));
    }

    @Test
    @DisplayName("400 e depois a mesma Idempotency-Key com o corpo corrigido: 201")
    void corrigeCorpoComAMesmaChave() {
        String idTransacao = UUID.randomUUID().toString();
        var chave = comChave();
        var valores = valoresBase(idTransacao);
        valores.put("valor", "\"1,5\"");
        try {
            api.post("/comprovantes", corpoComValores(valores), chave).status(400).cumpreContrato("ProblemDetails");

            valores.put("valor", "\"1.50\"");
            api.post("/comprovantes", corpoComValores(valores), chave).status(201).cumpreContrato("ComprovanteEmitido");
            assertEquals(1L, comprovantesDe(idTransacao));
        } finally {
            apagarPorIdTransacao(idTransacao);
        }
    }

    @Test
    @DisplayName("Limites aceitos: 9007199254740991, \"-0.50\" e \"\" em campo opcional TEXTO voltam iguais (201)")
    void limitesAceitos() {
        String idTransacao = UUID.randomUUID().toString();
        var valores = valoresBase(idTransacao);
        valores.put("numero_lote", "9007199254740991");
        valores.put("desconto_aplicado", "\"-0.50\"");
        valores.put("motivo_pagamento", "\"\"");
        try {
            var resposta = api.post("/comprovantes", corpoComValores(valores), comChave()).status(201)
                    .cumpreContrato("ComprovanteEmitido");
            var devolvidos = resposta.json().get("valores");
            assertEquals(9007199254740991L, devolvidos.get("numero_lote").asLong());
            assertEquals("-0.50", devolvidos.get("desconto_aplicado").asString());
            assertEquals("", devolvidos.get("motivo_pagamento").asString());
            assertEquals(1L, comprovantesDe(idTransacao));
        } finally {
            apagarPorIdTransacao(idTransacao);
        }
    }

    @Test
    @DisplayName("Content-Type que não é application/json: 415")
    void tipoDeMidia() {
        api.enviar("POST", "/comprovantes", corpoMinimo(UUID.randomUUID().toString()),
                Map.of("Content-Type", "text/plain", "Idempotency-Key", UUID.randomUUID().toString()))
                .status(415).cumpreContrato("ProblemDetails");
    }

    /**
     * O banco recusa a gravação porque a linha contém o valor (CHECK temporário, NOT VALID). O log da falha registra o
     * SQLSTATE e NÃO o valor do comprovante: o detalhe do servidor fica fora da mensagem do driver
     * (logServerErrorDetail=false na URL). O CHECK sai no finally.
     */
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    @DisplayName("Banco recusa a linha por causa do valor: 409, log com SQLSTATE 23514 sem o valor do comprovante")
    void logNaoRegistraValorDoComprovante(CapturedOutput saida) {
        String segredo = "SEGREDO-123";
        String idTransacao = UUID.randomUUID().toString();
        Admin.executar("ALTER TABLE comprovantes.comprovante ADD CONSTRAINT ck_teste_sem_segredo "
                + "CHECK (valores ->> 'cpf_pagador' <> 'SEGREDO-123') NOT VALID");
        try {
            String corpo = corpoMinimo(idTransacao).replace("\"cpf_pagador\":\"12345678909\"",
                    "\"cpf_pagador\":\"" + segredo + "\"");
            api.post("/comprovantes", corpo, comChave()).status(409).cumpreContrato("ProblemDetails")
                    .semDetalhesInternos();

            assertTrue(saida.getOut().contains("SQLSTATE 23514"), "o log deveria registrar o SQLSTATE 23514");
            assertFalse(saida.getOut().contains(segredo), "o log não pode trazer o valor do comprovante");
        } finally {
            Admin.executar("ALTER TABLE comprovantes.comprovante DROP CONSTRAINT IF EXISTS ck_teste_sem_segredo");
        }
    }

    /** Apaga o modelo e as partes criadas pelo teste; ids nulos (setup que não chegou lá) são ignorados. */
    private static void apagarModeloAmbiguo(String idModelo, String te, String tv, long... campos) {
        var sqls = new java.util.ArrayList<String>();
        sqls.add("DELETE FROM catalogo.modelo WHERE id_modelo = '" + idModelo + "'");
        if (te != null) {
            sqls.add("DELETE FROM catalogo.template_estrutural_campo WHERE id_template_estrutural = '" + te + "'");
            sqls.add("DELETE FROM catalogo.template_estrutural WHERE id_template_estrutural = '" + te + "'");
        }
        if (tv != null) {
            sqls.add("DELETE FROM catalogo.template_variavel_campo WHERE id_template_variavel = '" + tv + "'");
            sqls.add("DELETE FROM catalogo.template_variavel WHERE id_template_variavel = '" + tv + "'");
        }
        for (long campo : campos) {
            sqls.add("DELETE FROM catalogo.campo WHERE id_campo = " + campo);
        }
        Admin.apagarIgnorandoTriggers(sqls.toArray(String[]::new));
    }

    /**
     * Modelo já ATIVO com dois campos "codigo" de tipos diferentes (um TEXTO no estrutural, um INTEIRO no variável).
     * A publicação agora recusa isso (422), então só um modelo publicado antes da regra chega aqui: monta-se pela
     * conexão de administrador. As partes entram antes do modelo, porque os triggers da v1.0.05 barram alterar a
     * associação de template já usado por modelo publicado.
     */
    @Test
    @DisplayName("Modelo ATIVO com nome ambíguo: 409 com título e mensagem do contrato, nada gravado e a chave livre")
    void modeloAmbiguoNaoEmite() {
        String sufixo = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String nome = "cod" + sufixo;
        String idModelo = "CAMB" + sufixo.substring(0, 5).toUpperCase(Locale.ROOT);
        String chave = UUID.randomUUID().toString();
        String te = null;
        String tv = null;
        long campoTexto = 0;
        long campoInteiro = 0;
        try {
            campoTexto = Admin.numero("INSERT INTO catalogo.campo (nome_campo, tipo_dado) VALUES (?, 'TEXTO') "
                    + "RETURNING id_campo", nome);
            campoInteiro = Admin.numero("INSERT INTO catalogo.campo (nome_campo, tipo_dado) VALUES (?, 'INTEIRO') "
                    + "RETURNING id_campo", "Cod" + sufixo);
            te = Admin.valor("INSERT INTO catalogo.template_estrutural (nome_template, situacao) "
                    + "VALUES (?, 'PUBLICADO') RETURNING id_template_estrutural::text", "Estrutura " + sufixo).toString();
            tv = Admin.valor("INSERT INTO catalogo.template_variavel (nome_template, situacao) "
                    + "VALUES (?, 'PUBLICADO') RETURNING id_template_variavel::text", "Variável " + sufixo).toString();
            Admin.executar("INSERT INTO catalogo.template_estrutural_campo (id_template_estrutural, id_campo, ordem, "
                    + "aceita_nulo_vazio, posicao_indexador) VALUES (CAST(? AS uuid), ?, 1, false, 1)", te, campoTexto);
            Admin.executar("INSERT INTO catalogo.template_variavel_campo (id_template_variavel, id_campo, ordem, "
                    + "aceita_nulo_vazio) VALUES (CAST(? AS uuid), ?, 1, true)", tv, campoInteiro);
            Admin.executar("INSERT INTO catalogo.modelo (id_modelo, versao, descricao, situacao, "
                    + "id_template_estrutural, id_template_variavel) VALUES (?, 9, 'Ambíguo', 'ATIVO', "
                    + "CAST(? AS uuid), CAST(? AS uuid))", idModelo, te, tv);

            var resposta = api.post("/comprovantes", "{\"idModelo\":\"" + idModelo + "\",\"versao\":9,\"valores\":{\""
                    + nome + "\":\"abc\"}}", Map.of("Idempotency-Key", chave)).status(409)
                    .cumpreContrato("ProblemDetails").semDetalhesInternos();

            assertEquals("Modelo com campos ambíguos", resposta.json().get("title").asString());
            assertEquals("O modelo " + idModelo + " versão 9 tem campos diferentes com o mesmo nome (" + nome
                    + ") e não pode emitir comprovante.", resposta.json().get("detail").asString());
            assertEquals(0L, Admin.numero("SELECT count(*) FROM comprovantes.comprovante WHERE valores ->> ? "
                    + "IS NOT NULL", nome));
            // a reserva da chave foi desfeita junto com a transação (design D8)
            assertEquals(0L, chavesDe(chave));
        } finally {
            apagarModeloAmbiguo(idModelo, te, tv, campoTexto, campoInteiro);
        }
    }
}