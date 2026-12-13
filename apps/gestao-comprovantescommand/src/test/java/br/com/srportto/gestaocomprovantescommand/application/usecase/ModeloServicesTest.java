package br.com.srportto.gestaocomprovantescommand.application.usecase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.domain.exception.ModeloJaExisteException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ModeloPublicadoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.RecursoNaoEncontradoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.VersaoDesatualizadaException;
import br.com.srportto.gestaocomprovantescommand.domain.model.Alteracao;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.Modelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Versao;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.AlterarModeloUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.CriarModeloUseCase;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** POST e PATCH de modelo: RASCUNHO, referências a templates (422), publicado (409), If-Match (412), 404. */
class ModeloServicesTest {

    PortasEmMemoria portas;
    CriarModeloUseCase criar;
    AlterarModeloUseCase alterar;
    TemplateEstrutural estruturalRascunho;
    TemplateEstrutural estruturalPublicado;
    TemplateVariavel variavel;
    Modelo rascunho;

    @BeforeEach
    void iniciar() {
        portas = new PortasEmMemoria();
        estruturalRascunho = portas.estruturais.semear(SituacaoTemplate.RASCUNHO, List.of());
        estruturalPublicado = portas.estruturais.semear(SituacaoTemplate.PUBLICADO, List.of());
        variavel = portas.variaveis.semear(SituacaoTemplate.RASCUNHO, List.of());
        rascunho = portas.modelos.semear("COMPPIX", 3, SituacaoModelo.RASCUNHO, estruturalPublicado.idTemplate(),
                variavel.idTemplate(), 4);
        portas.modelos.semear("COMPPIX", 2, SituacaoModelo.ATIVO, estruturalPublicado.idTemplate(),
                variavel.idTemplate(), 1);
        criar = new CriarModeloService(portas.transacao, portas.chaves, portas.modelos, portas.estruturais,
                portas.variaveis, PortasEmMemoria::representar);
        alterar = new AlterarModeloService(portas.transacao, portas.modelos, portas.estruturais, portas.variaveis,
                PortasEmMemoria.RELOGIO);
    }

    private static ChaveModelo chave(String id, int versao) {
        return new ChaveModelo(new IdModelo(id), new Versao(versao));
    }

    // ---------------------------------------------------------------- criar

    @Test
    @DisplayName("idModelo novo sem partes: 201 na versão 1, RASCUNHO e os dois templates nulos")
    void criaSemPartes() {
        var resposta = criar.criar(new CriarModeloUseCase.Comando("k1", "COMPDOC", "Comprovante DOC", null, null));
        assertEquals("/modelos/COMPDOC/versoes/1", resposta.location());
        Modelo criado = portas.modelos.linhas.get(chave("COMPDOC", 1));
        assertEquals(SituacaoModelo.RASCUNHO, criado.situacao());
        assertNull(criado.idTemplateEstrutural());
        assertNull(criado.idTemplateVariavel());
    }

    @Test
    @DisplayName("idModelo novo com partes existentes; referenciar template PUBLICADO não o altera")
    void criaComPartes() {
        criar.criar(new CriarModeloUseCase.Comando("k1", "PIXNOVO", "PIX novo",
                estruturalPublicado.idTemplate().toString(), variavel.idTemplate().toString()));
        Modelo criado = portas.modelos.linhas.get(chave("PIXNOVO", 1));
        assertEquals(estruturalPublicado.idTemplate(), criado.idTemplateEstrutural());
        assertEquals(estruturalPublicado, portas.estruturais.linhas.get(estruturalPublicado.idTemplate()));
    }

    @Test
    @DisplayName("idModelo que já tem versões: 409 com o detalhe do clone e o modelo existente não muda")
    void idModeloExistente() {
        var antes = portas.modelos.linhas.get(chave("COMPPIX", 2));
        var erro = assertThrows(ModeloJaExisteException.class,
                () -> criar.criar(new CriarModeloUseCase.Comando("k1", "COMPPIX", "outro", null, null)));
        assertTrue(erro.getMessage().contains("POST /modelos/COMPPIX/versoes/{versao}/clones"));
        assertEquals(antes, portas.modelos.linhas.get(chave("COMPPIX", 2)));
        assertEquals(2, portas.modelos.linhas.size());
    }

    @Test
    @DisplayName("Template estrutural inexistente: 422 apontando idTemplateEstrutural, nada gravado")
    void templateInexistente() {
        assertEquals(List.of("idTemplateEstrutural"), Erros.de422(() -> criar.criar(new CriarModeloUseCase.Comando(
                "k1", "COMPDOC", "DOC", UUID.randomUUID().toString(), null))));
        assertTrue(portas.chaves.linhas.isEmpty());
        assertEquals(2, portas.modelos.linhas.size());
    }

    @Test
    @DisplayName("idModelo \"comp pix\" e descrição vazia: 400 com os dois erros, sem abrir transação")
    void variosErros() {
        assertEquals(List.of("idModelo", "descricao"), Erros.de400(() -> criar.criar(
                new CriarModeloUseCase.Comando("k1", "comp pix", " ", null, null))));
        assertEquals(0, portas.transacao.iniciadas);
    }

    // ---------------------------------------------------------------- alterar

    private AlterarModeloUseCase.Comando patch(String id, int versao, long ifMatch, Alteracao<String> descricao,
            Alteracao<String> estrutural, Alteracao<String> variavelPatch) {
        return new AlterarModeloUseCase.Comando(id, versao, ifMatch, descricao, estrutural, variavelPatch);
    }

    @Test
    @DisplayName("Rascunho: troca descrição e template; versão sobe e data de atualização é renovada")
    void alteraRascunho() {
        Modelo alterado = alterar.alterar(patch("COMPPIX", 3, 4, Alteracao.define("PIX v3 revisado"),
                Alteracao.define(estruturalRascunho.idTemplate().toString()), Alteracao.mantem()));
        assertEquals("PIX v3 revisado", alterado.descricao().valor());
        assertEquals(estruturalRascunho.idTemplate(), alterado.idTemplateEstrutural());
        assertEquals(variavel.idTemplate(), alterado.idTemplateVariavel());
        assertEquals(5, alterado.versaoControle());
        assertEquals(PortasEmMemoria.AGORA, alterado.dataHoraAtualizacao());
    }

    @Test
    @DisplayName("idTemplateVariavel null desvincula a parte")
    void desvincula() {
        Modelo alterado = alterar.alterar(patch("COMPPIX", 3, 4, Alteracao.mantem(), Alteracao.mantem(),
                Alteracao.define(null)));
        assertNull(alterado.idTemplateVariavel());
    }

    @Test
    @DisplayName("Modelo ATIVO: 409 e nada muda")
    void publicado() {
        var antes = portas.modelos.linhas.get(chave("COMPPIX", 2));
        assertThrows(ModeloPublicadoException.class, () -> alterar.alterar(patch("COMPPIX", 2, 1,
                Alteracao.define("x"), Alteracao.mantem(), Alteracao.mantem())));
        assertEquals(antes, portas.modelos.linhas.get(chave("COMPPIX", 2)));
    }

    @Test
    @DisplayName("Modelo inexistente: 404")
    void inexistente() {
        assertThrows(RecursoNaoEncontradoException.class, () -> alterar.alterar(patch("COMPPIX", 999, 0,
                Alteracao.define("x"), Alteracao.mantem(), Alteracao.mantem())));
    }

    @Test
    @DisplayName("If-Match com versão antiga: 412 e nada muda")
    void versaoDesatualizada() {
        assertThrows(VersaoDesatualizadaException.class, () -> alterar.alterar(patch("COMPPIX", 3, 3,
                Alteracao.define("x"), Alteracao.mantem(), Alteracao.mantem())));
        assertEquals(rascunho, portas.modelos.linhas.get(rascunho.chave()));
    }

    @Test
    @DisplayName("Template inexistente no patch: 422 e nada muda")
    void templateInexistenteNoPatch() {
        assertEquals(List.of("idTemplateVariavel"), Erros.de422(() -> alterar.alterar(patch("COMPPIX", 3, 4,
                Alteracao.mantem(), Alteracao.mantem(), Alteracao.define(UUID.randomUUID().toString())))));
        assertEquals(rascunho, portas.modelos.linhas.get(rascunho.chave()));
    }

    @Test
    @DisplayName("Patch vazio ou com descrição nula: 400 sem abrir transação")
    void patchInvalido() {
        assertEquals(List.of("corpo"), Erros.de400(() -> alterar.alterar(patch("COMPPIX", 3, 4,
                Alteracao.mantem(), Alteracao.mantem(), Alteracao.mantem()))));
        assertEquals(List.of("descricao"), Erros.de400(() -> alterar.alterar(patch("COMPPIX", 3, 4,
                Alteracao.define(null), Alteracao.mantem(), Alteracao.mantem()))));
        assertEquals(0, portas.transacao.iniciadas);
    }
}
