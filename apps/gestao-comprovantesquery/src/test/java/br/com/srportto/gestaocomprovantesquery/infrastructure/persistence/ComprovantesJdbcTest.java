package br.com.srportto.gestaocomprovantesquery.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantesquery.BancoDeTeste;
import br.com.srportto.gestaocomprovantesquery.domain.model.ComprovanteResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.ConsultaComprovantes;
import br.com.srportto.gestaocomprovantesquery.domain.model.Pagina;
import br.com.srportto.gestaocomprovantesquery.domain.port.out.Comprovantes;
import java.math.BigInteger;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Adaptador JDBC dos comprovantes contra o PostgreSQL real (imagem do catálogo + migrations + seed), com a role de
 * leitura. A role só tem SELECT: os comprovantes de teste são emitidos pela conexão admin
 * ({@link BancoDeTeste#conexaoAdmin()}) e apagados ao final, para não sujar as outras classes de teste.
 *
 * <p>Seed deste teste (7 comprovantes). Ordem fixa da listagem: {@code data_hora_emissao DESC} com desempate
 * {@code id_comprovante DESC} (D10) — os ids terminam em 01 a 07, então a ordem esperada sem filtro é
 * 03, 01, 02, 05, 04, 07, 06 (05 e 04 empatam às 12:00; 07 e 06 empatam às 11:00).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class ComprovantesJdbcTest {

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registro) {
        BancoDeTeste.registrar(registro);
    }

    @Autowired
    Comprovantes comprovantes;

    @BeforeAll
    static void semear() throws SQLException {
        try (var conexao = BancoDeTeste.conexaoAdmin();
                var st = conexao.createStatement()) {
            // apaga antes de semear: se uma execução anterior caiu no meio, o seed não duplica
            st.execute("DELETE FROM comprovantes.comprovante");
            st.execute("""
                    INSERT INTO comprovantes.comprovante
                      (id_comprovante, id_modelo, versao, valores, indexadores, data_hora_emissao)
                    VALUES
                      ('aaaaaaaa-0000-0000-0000-000000000001', 'COMPPIX', 2,
                       '{"valor": "150.00", "numero_lote": 7, "data_hora_transacao": "2026-12-19T14:30:00-03:00", "confirmado": true}'::jsonb,
                       '{"1": "PIX-A1", "2": "contato@a.com"}'::jsonb,
                       '2026-12-19T14:30:05-03'),
                      ('aaaaaaaa-0000-0000-0000-000000000002', 'COMPPIX', 2,
                       '{"valor": "80.00"}'::jsonb,
                       '{"1": "PIX-B2", "2": "contato@b.com"}'::jsonb,
                       '2026-12-19T13:00:00-03'),
                      ('aaaaaaaa-0000-0000-0000-000000000003', 'COMPTED', 1,
                       '{"valor": "2500.00", "tipo_pagamento": "TED"}'::jsonb,
                       '{"1": "TED-C3"}'::jsonb,
                       '2026-12-19T15:00:00-03'),
                      ('aaaaaaaa-0000-0000-0000-000000000004', 'COMPPIX', 2,
                       '{"valor": "12.00"}'::jsonb,
                       '{"1": "PIX-E4", "2": "empate@x.com"}'::jsonb,
                       '2026-12-19T12:00:00-03'),
                      ('aaaaaaaa-0000-0000-0000-000000000005', 'COMPPIX', 2,
                       '{"valor": "10.00", "anotacao": null}'::jsonb,
                       '{"1": "PIX-E5", "2": "empate@x.com"}'::jsonb,
                       '2026-12-19T12:00:00-03'),
                      ('aaaaaaaa-0000-0000-0000-000000000006', 'COMPPIX', 2,
                       '{"valor": "5.00"}'::jsonb,
                       '{"1": "pix-case", "2": "caixa@x.com"}'::jsonb,
                       '2026-12-19T11:00:00-03'),
                      ('aaaaaaaa-0000-0000-0000-000000000007', 'COMPPIX', 2,
                       '{"valor": "6.00"}'::jsonb,
                       '{"1": "PIX-CASE", "2": "caixa@x.com"}'::jsonb,
                       '2026-12-19T11:00:00-03')
                    """);
        }
    }

    @AfterAll
    static void limpar() throws SQLException {
        try (var conexao = BancoDeTeste.conexaoAdmin();
                var st = conexao.createStatement()) {
            st.execute("DELETE FROM comprovantes.comprovante");
        }
    }

    private static ConsultaComprovantes consulta(String i1, String i2, String i3, String i4, String i5,
            String page, String size) {
        return ConsultaComprovantes.de(i1, i2, i3, i4, i5, page, size, List.of(), List.of());
    }

    /** Linha gravada com número acima de 64 bits (antes da validação de faixa): a leitura não pode falhar. */
    private static void inserirComNumeroGrande() throws SQLException {
        try (var conexao = BancoDeTeste.conexaoAdmin();
                var st = conexao.createStatement()) {
            st.execute("""
                    INSERT INTO comprovantes.comprovante
                      (id_comprovante, id_modelo, versao, valores, indexadores, data_hora_emissao)
                    VALUES
                      ('aaaaaaaa-0000-0000-0000-000000000008', 'COMPPIX', 2,
                       '{"valor": "1.00", "numero_lote": 9223372036854775808}'::jsonb,
                       '{"1": "LOTE-GRANDE"}'::jsonb,
                       '2026-12-19T10:00:00-03')
                    """);
        }
    }

    /** Remove a linha de {@link #inserirComNumeroGrande()}, para as contagens dos outros testes continuarem valendo. */
    private static void removerComNumeroGrande() throws SQLException {
        try (var conexao = BancoDeTeste.conexaoAdmin();
                var st = conexao.createStatement()) {
            st.execute("DELETE FROM comprovantes.comprovante WHERE id_comprovante = 'aaaaaaaa-0000-0000-0000-000000000008'");
        }
    }

    /** Últimos dois caracteres do id (o seed usa ids 01 a 07 para conferir a ordem). */
    private static List<String> sufixos(List<ComprovanteResumo> itens) {
        return itens.stream().map(i -> i.idComprovante().toString().substring(34)).toList();
    }

    private Pagina<ComprovanteResumo> listar(String i1, String i2, String i3, String i4, String i5) {
        return comprovantes.listar(consulta(i1, i2, i3, i4, i5, null, null));
    }

    private Pagina<ComprovanteResumo> listar(String i1, String i2, String i3, String i4, String i5,
            String page, String size) {
        return comprovantes.listar(consulta(i1, i2, i3, i4, i5, page, size));
    }

    @Test
    @DisplayName("Sem filtro: todos os 7, na ordem fixa (emissão DESC, desempate por id DESC)")
    void semFiltro() {
        var pagina = listar(null, null, null, null, null);
        assertEquals(List.of("03", "01", "02", "05", "04", "07", "06"), sufixos(pagina.items()));
        assertEquals(7, pagina.pagination().totalElements());
        assertEquals(1, pagina.pagination().totalPages());
    }

    @Test
    @DisplayName("Empate de emissão: o desempate é id_comprovante DESC (05 antes de 04; 07 antes de 06)")
    void empateDesempatePorId() {
        assertEquals(List.of("05", "04"), sufixos(listar(null, "empate@x.com", null, null, null).items()));
        assertEquals(List.of("07", "06"), sufixos(listar(null, "caixa@x.com", null, null, null).items()));
    }

    @Test
    @DisplayName("Filtro único por posição de indexador (contenção @>, D3)")
    void filtroUnico() {
        var pagina = listar("PIX-A1", null, null, null, null);
        assertEquals(List.of("01"), sufixos(pagina.items()));
        assertEquals(1, pagina.pagination().totalElements());
    }

    @Test
    @DisplayName("Igualdade estrita: diferença de maiúsculas/minúsculas não casa (D3)")
    void igualdadeEstritaDeCaixa() {
        assertTrue(listar("pix-a1", null, null, null, null).items().isEmpty());
        assertEquals(List.of("07"), sufixos(listar("PIX-CASE", null, null, null, null).items()));
    }

    @Test
    @DisplayName("Filtros combinados por E; posição sem filtro não restringe")
    void combinadosPorE() {
        assertEquals(List.of("05"), sufixos(listar("PIX-E5", "empate@x.com", null, null, null).items()));
        assertTrue(listar("PIX-E5", "contato@a.com", null, null, null).items().isEmpty());
        // posição 2 ausente não restringe: o filtro só na posição 1 devolve o mesmo que filtro único
        assertEquals(List.of("03"), sufixos(listar("TED-C3", null, null, null, null).items()));
    }

    @Test
    @DisplayName("Sem correspondência: items vazio e total 0")
    void semCorrespondencia() {
        var pagina = listar("NAO-EXISTE", null, null, null, null);
        assertTrue(pagina.items().isEmpty());
        assertEquals(0, pagina.pagination().totalElements());
        assertEquals(0, pagina.pagination().totalPages());
    }

    @Test
    @DisplayName("Página além da última: items vazio e total real")
    void alemDaUltima() {
        var pagina = listar(null, null, null, null, null, "99", "20");
        assertTrue(pagina.items().isEmpty());
        assertEquals(7, pagina.pagination().totalElements());
    }

    @Test
    @DisplayName("Paginação offset: página 2 de size 3 traz o 4º, 5º e 6º da ordem fixa")
    void paginacao() {
        var pagina = listar(null, null, null, null, null, "2", "3");
        assertEquals(List.of("05", "04", "07"), sufixos(pagina.items()));
        assertEquals(7, pagina.pagination().totalElements());
        assertEquals(3, pagina.pagination().totalPages());
    }

    @Test
    @DisplayName("Item autossuficiente: indexadores por posição, valores na forma da emissão (Q1) e instante da emissão")
    void itemAutossuficiente() {
        var item = listar("PIX-A1", null, null, null, null).items().getFirst();
        assertEquals("aaaaaaaa-0000-0000-0000-000000000001", item.idComprovante().toString());
        assertEquals("COMPPIX", item.idModelo());
        assertEquals(2, item.versao());
        assertEquals(Map.of("1", "PIX-A1", "2", "contato@a.com"), item.indexadores());
        // Q1: DECIMAL/TEXTO/UUID -> string; INTEIRO -> inteiro JSON; DATA_HORA -> texto ISO; BOOLEANO -> booleano
        assertEquals("150.00", item.valores().get("valor"));
        assertEquals(7, item.valores().get("numero_lote"));
        assertEquals("2026-12-19T14:30:00-03:00", item.valores().get("data_hora_transacao"));
        assertEquals(true, item.valores().get("confirmado"));
        assertEquals(OffsetDateTime.parse("2026-12-19T14:30:05-03:00").toInstant(),
                item.dataHoraEmissao().toInstant());

        // valor nulo do jsonb sobrevive como null no mapa (a chave continua presente)
        var outro = listar("PIX-E5", null, null, null, null).items().getFirst();
        assertTrue(outro.valores().containsKey("anotacao"));
        assertEquals(null, outro.valores().get("anotacao"));
    }

    @Test
    @DisplayName("Número acima de 64 bits já gravado: a listagem responde e devolve o valor exato, sem arredondar")
    void numeroAcimaDe64Bits() throws SQLException {
        inserirComNumeroGrande();
        try {
            var pagina = listar("LOTE-GRANDE", null, null, null, null);
            assertEquals(1, pagina.items().size());
            assertEquals(new BigInteger("9223372036854775808"), pagina.items().getFirst().valores().get("numero_lote"));
        } finally {
            removerComNumeroGrande();
        }
    }
}