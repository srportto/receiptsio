package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ConflitoNoBancoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.VersaoDesatualizadaException;
import br.com.srportto.gestaocomprovantescommand.domain.model.Alteracao;
import br.com.srportto.gestaocomprovantescommand.domain.model.campo.Campo;
import br.com.srportto.gestaocomprovantescommand.domain.model.campo.NovoCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.AlteracaoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.Modelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.NovoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Nome;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.TipoDado;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Versao;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Campos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Modelos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;
import java.sql.Timestamp;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Ida e volta de campo e modelo contra o banco real (seed + gravação com a role catalogo_escrita). */
class CamposEModelosJpaTest extends IntegracaoPersistencia {

    @Autowired
    Campos campos;
    @Autowired
    Modelos modelos;
    @Autowired
    Transacao transacao;

    private static long idCampoSeed(String nome, String tipo) {
        return Admin.numero("SELECT id_campo FROM catalogo.campo WHERE nome_campo = ? AND tipo_dado = ?", nome, tipo);
    }

    @Test
    @DisplayName("Campo do seed lido com nome, tipo e datas do banco")
    void campoDoSeed() {
        long idValor = idCampoSeed("valor", "DECIMAL");
        Campo campo = transacao.consultar(() -> campos.buscar(new IdCampo(idValor))).orElseThrow();
        assertEquals("valor", campo.nomeCampo().valor());
        assertEquals(TipoDado.DECIMAL, campo.tipoDado());
        assertNotNull(campo.dataHoraCriacao());
    }

    @Test
    @DisplayName("Criar campo: id da identity, data de criação preenchida pelo banco; relido igual")
    void criarCampo() {
        Campo criado = transacao.executar(() -> campos.criar(
                new NovoCampo(new Nome("it_codigo_autenticacao"), TipoDado.TEXTO, null)));
        assertTrue(criado.idCampo().valor() > 0);
        assertNotNull(criado.dataHoraCriacao());
        Campo relido = transacao.consultar(() -> campos.buscar(criado.idCampo())).orElseThrow();
        assertEquals(criado.nomeCampo(), relido.nomeCampo());
        assertTrue(criado.dataHoraCriacao().isEqual(relido.dataHoraCriacao()));
    }

    @Test
    @DisplayName("Nome e tipo repetidos (sem distinguir maiúsculas): a UNIQUE do banco vira 409")
    void campoRepetidoNoBanco() {
        assertTrue(transacao.consultar(() -> campos.existeComNomeETipo(new Nome("VALOR"), TipoDado.DECIMAL)));
        assertFalse(transacao.consultar(() -> campos.existeComNomeETipo(new Nome("VALOR"), TipoDado.UUID)));
        assertThrows(ConflitoNoBancoException.class, () -> transacao.executar(() -> campos.criar(
                new NovoCampo(new Nome("Valor"), TipoDado.DECIMAL, null))));
    }

    @Test
    @DisplayName("buscarPorIds: conjunto vazio sem consulta inválida; ausentes ficam fora")
    void buscarPorIds() {
        assertEquals(Map.of(), transacao.consultar(() -> campos.buscarPorIds(Set.of())));
        long idValor = idCampoSeed("valor", "DECIMAL");
        var encontrados = transacao.consultar(
                () -> campos.buscarPorIds(Set.of(new IdCampo(idValor), new IdCampo(999_999))));
        assertEquals(Set.of(new IdCampo(idValor)), encontrados.keySet());
    }

    @Test
    @DisplayName("Modelo do seed: COMPPIX v2 ATIVO com os dois templates")
    void modeloDoSeed() {
        Modelo modelo = transacao.consultar(() -> modelos.buscar(chave("COMPPIX", 2))).orElseThrow();
        assertEquals(SituacaoModelo.ATIVO, modelo.situacao());
        assertNotNull(modelo.idTemplateEstrutural());
        assertNotNull(modelo.idTemplateVariavel());
        assertTrue(transacao.consultar(() -> modelos.existe(chave("COMPPIX", 2))));
        assertFalse(transacao.consultar(() -> modelos.existe(chave("COMPPIX", 999))));
    }

    @Test
    @DisplayName("Criar modelo sem partes: RASCUNHO, templates nulos, versão de controle 0")
    void criarModeloSemPartes() {
        Modelo criado = transacao.executar(() -> modelos.criar(chave("IT6A", 1), novoModelo("IT6A")));
        assertEquals(SituacaoModelo.RASCUNHO, criado.situacao());
        assertNull(criado.idTemplateEstrutural());
        assertEquals(0, criado.versaoControle());
        assertNotNull(criado.dataHoraCriacao());
    }

    @Test
    @DisplayName("Alterar modelo: versão sobe, atualização renovada e data_hora_criacao intocada no banco")
    void alterarNaoTocaCriacao() {
        transacao.executar(() -> modelos.criar(chave("IT6B", 1), novoModelo("IT6B")));
        Object criacaoAntes = Admin.valor(
                "SELECT data_hora_criacao FROM catalogo.modelo WHERE id_modelo = 'IT6B' AND versao = 1");

        Modelo alterado = transacao.executar(() -> {
            Modelo atual = modelos.buscar(chave("IT6B", 1)).orElseThrow();
            return modelos.alterar(atual.alterar(new AlteracaoModelo(Alteracao.define(new Descricao("nova")),
                    Alteracao.mantem(), Alteracao.mantem()), AGORA));
        });

        assertEquals(1, alterado.versaoControle());
        assertEquals(criacaoAntes, Admin.valor(
                "SELECT data_hora_criacao FROM catalogo.modelo WHERE id_modelo = 'IT6B' AND versao = 1"));
        var atualizacao = (Timestamp) Admin.valor("SELECT data_hora_atualizacao FROM catalogo.modelo "
                + "WHERE id_modelo = 'IT6B' AND versao = 1");
        assertEquals(AGORA.toInstant(), atualizacao.toInstant());
        assertEquals(1L, Admin.numero(
                "SELECT data_version FROM catalogo.modelo WHERE id_modelo = 'IT6B' AND versao = 1"));
    }

    @Test
    @DisplayName("Gravar a partir de versão desatualizada: 412")
    void alterarVersaoDesatualizada() {
        Modelo criado = transacao.executar(() -> modelos.criar(chave("IT6C", 1), novoModelo("IT6C")));
        var antigo = new Modelo(criado.chave(), new Descricao("x"), criado.situacao(), null, null,
                criado.versaoControle() - 1, criado.dataHoraCriacao(), AGORA);
        assertThrows(VersaoDesatualizadaException.class, () -> transacao.executar(() -> modelos.alterar(antigo)));
    }

    private static ChaveModelo chave(String id, int versao) {
        return new ChaveModelo(new IdModelo(id), new Versao(versao));
    }

    private static NovoModelo novoModelo(String id) {
        return new NovoModelo(new IdModelo(id), new Descricao("Modelo de teste " + id), null, null);
    }
}
