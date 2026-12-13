package br.com.srportto.gestaocomprovantesquery.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import br.com.srportto.gestaocomprovantesquery.application.usecase.DetalharTemplateService;
import br.com.srportto.gestaocomprovantesquery.application.usecase.ListarCamposService;
import br.com.srportto.gestaocomprovantesquery.application.usecase.ListarTemplatesService;
import br.com.srportto.gestaocomprovantesquery.domain.exception.TemplateNaoEncontradoException;
import br.com.srportto.gestaocomprovantesquery.domain.model.CampoEstrutural;
import br.com.srportto.gestaocomprovantesquery.domain.model.CampoResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.CampoVariavel;
import br.com.srportto.gestaocomprovantesquery.domain.model.FiltroCampos;
import br.com.srportto.gestaocomprovantesquery.domain.model.FiltroTemplates;
import br.com.srportto.gestaocomprovantesquery.domain.model.IdTemplate;
import br.com.srportto.gestaocomprovantesquery.domain.model.ModeloReferencia;
import br.com.srportto.gestaocomprovantesquery.domain.model.PageRequest;
import br.com.srportto.gestaocomprovantesquery.domain.model.Pagina;
import br.com.srportto.gestaocomprovantesquery.domain.model.Situacao;
import br.com.srportto.gestaocomprovantesquery.domain.model.SituacaoTemplate;
import br.com.srportto.gestaocomprovantesquery.domain.model.TemplateDetalhe;
import br.com.srportto.gestaocomprovantesquery.domain.model.TemplateResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.TipoDado;
import br.com.srportto.gestaocomprovantesquery.domain.model.TipoTemplate;
import br.com.srportto.gestaocomprovantesquery.domain.port.out.CatalogoCampos;
import br.com.srportto.gestaocomprovantesquery.domain.port.out.CatalogoTemplates;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Casos de uso de campos e templates com as portas simuladas: filtro repassado e ausência vira exceção. */
class CasosDeUsoCatalogoTest {

    private static final OffsetDateTime AGORA = OffsetDateTime.parse("2026-11-22T15:00:00-03:00");
    private static final IdTemplate ID = IdTemplate.de("0190a1b2-0000-7000-8000-000000000011");

    /** Porta de campos simulada: registra o filtro e devolve a página preparada. */
    static class CamposFalsos implements CatalogoCampos {
        final List<FiltroCampos> filtros = new ArrayList<>();
        Pagina<CampoResumo> pagina;

        @Override
        public Pagina<CampoResumo> listar(FiltroCampos filtro) {
            filtros.add(filtro);
            return pagina;
        }
    }

    /** Porta de templates simulada: registra o tipo e o filtro ou o id pedido. */
    static class TemplatesFalsos implements CatalogoTemplates {
        final List<String> chamadas = new ArrayList<>();
        Pagina<TemplateResumo> pagina;
        Optional<TemplateDetalhe<CampoEstrutural>> estrutural = Optional.empty();
        Optional<TemplateDetalhe<CampoVariavel>> variavel = Optional.empty();

        @Override
        public Pagina<TemplateResumo> listar(TipoTemplate tipo, FiltroTemplates filtro) {
            chamadas.add("listar " + tipo + " " + filtro);
            return pagina;
        }

        @Override
        public Optional<TemplateDetalhe<CampoEstrutural>> buscarEstrutural(IdTemplate id) {
            chamadas.add("estrutural " + id.valor());
            return estrutural;
        }

        @Override
        public Optional<TemplateDetalhe<CampoVariavel>> buscarVariavel(IdTemplate id) {
            chamadas.add("variavel " + id.valor());
            return variavel;
        }
    }

    private static <C> TemplateDetalhe<C> detalhe(List<C> campos) {
        return TemplateDetalhe.de(ID.valor(), "Estrutura PIX v2", null, SituacaoTemplate.PUBLICADO, AGORA, AGORA,
                campos, List.of(new ModeloReferencia("COMPPIX", 2, Situacao.ATIVO)));
    }

    @Test
    @DisplayName("Listar campos repassa o filtro à porta e devolve a página dela")
    void listarCampos() {
        var porta = new CamposFalsos();
        var campo = new CampoResumo(13, "chave_pix_recebedor", TipoDado.TEXTO, "Chave PIX do recebedor", AGORA);
        porta.pagina = Pagina.de(List.of(campo), new PageRequest(1, 20), 1);
        var filtro = FiltroCampos.de("pix", "TEXTO", null, null);

        assertSame(porta.pagina, new ListarCamposService(porta).listar(filtro));
        assertEquals(List.of(filtro), porta.filtros);
    }

    @Test
    @DisplayName("Listar templates repassa o tipo e o filtro à porta")
    void listarTemplates() {
        var porta = new TemplatesFalsos();
        porta.pagina = Pagina.de(List.of(), new PageRequest(1, 20), 0);
        var filtro = FiltroTemplates.de("RASCUNHO", null, null, null);
        var servico = new ListarTemplatesService(porta);

        assertSame(porta.pagina, servico.listar(TipoTemplate.VARIAVEL, filtro));
        assertSame(porta.pagina, servico.listar(TipoTemplate.ESTRUTURAL, filtro));
        assertEquals(List.of("listar VARIAVEL " + filtro, "listar ESTRUTURAL " + filtro), porta.chamadas);
    }

    @Test
    @DisplayName("Detalhar devolve o template do tipo pedido")
    void detalhar() {
        var porta = new TemplatesFalsos();
        TemplateDetalhe<CampoEstrutural> estrutural = detalhe(List.of());
        TemplateDetalhe<CampoVariavel> variavel = detalhe(List.of());
        porta.estrutural = Optional.of(estrutural);
        porta.variavel = Optional.of(variavel);
        var servico = new DetalharTemplateService(porta);

        assertSame(estrutural, servico.detalharEstrutural(ID));
        assertSame(variavel, servico.detalharVariavel(ID));
        assertEquals(List.of("estrutural " + ID.valor(), "variavel " + ID.valor()), porta.chamadas);
    }

    @Test
    @DisplayName("Template ausente vira TemplateNaoEncontradoException com o tipo e o id na mensagem")
    void naoEncontrado() {
        var servico = new DetalharTemplateService(new TemplatesFalsos());

        var estrutural = assertThrows(TemplateNaoEncontradoException.class, () -> servico.detalharEstrutural(ID));
        assertEquals("Não existe o template estrutural " + ID.valor() + ".", estrutural.getMessage());
        var variavel = assertThrows(TemplateNaoEncontradoException.class, () -> servico.detalharVariavel(ID));
        assertEquals("Não existe o template variável " + ID.valor() + ".", variavel.getMessage());
    }

    @Test
    @DisplayName("modelosQueUsam: até 200 vêm inteiros; com 201 lidos, corta em 200 e sinaliza o truncamento")
    void tetoDeModelosQueUsam() {
        var duzentos = referencias(200);
        var ate200 = TemplateDetalhe.de(ID.valor(), "x", null, SituacaoTemplate.RASCUNHO, AGORA, AGORA, List.of(),
                duzentos);
        assertEquals(200, ate200.modelosQueUsam().size());
        assertEquals(false, ate200.modelosQueUsamTruncado());

        var acima = TemplateDetalhe.de(ID.valor(), "x", null, SituacaoTemplate.RASCUNHO, AGORA, AGORA, List.of(),
                referencias(TemplateDetalhe.LIMITE_MODELOS_QUE_USAM + 1));
        assertEquals(duzentos, acima.modelosQueUsam());
        assertEquals(true, acima.modelosQueUsamTruncado());
    }

    private static List<ModeloReferencia> referencias(int quantidade) {
        var lista = new ArrayList<ModeloReferencia>();
        for (int i = 1; i <= quantidade; i++) {
            lista.add(new ModeloReferencia("M" + i, 1, Situacao.RASCUNHO));
        }
        return lista;
    }
}
