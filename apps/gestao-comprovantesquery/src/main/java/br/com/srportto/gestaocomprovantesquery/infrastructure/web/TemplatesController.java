package br.com.srportto.gestaocomprovantesquery.infrastructure.web;

import br.com.srportto.gestaocomprovantesquery.domain.model.CampoEstrutural;
import br.com.srportto.gestaocomprovantesquery.domain.model.CampoVariavel;
import br.com.srportto.gestaocomprovantesquery.domain.model.FiltroTemplates;
import br.com.srportto.gestaocomprovantesquery.domain.model.IdTemplate;
import br.com.srportto.gestaocomprovantesquery.domain.model.Pagina;
import br.com.srportto.gestaocomprovantesquery.domain.model.TemplateDetalhe;
import br.com.srportto.gestaocomprovantesquery.domain.model.TemplateResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.TipoTemplate;
import br.com.srportto.gestaocomprovantesquery.domain.port.in.DetalharTemplateUseCase;
import br.com.srportto.gestaocomprovantesquery.domain.port.in.ListarTemplatesUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Adaptador de entrada REST dos templates (estruturais e variáveis), somente leitura. O contrato está em
 * {@code docs/contratos-rest/gestao-comprovantesquery/openapi.yaml}.
 *
 * <p>Validação antes do banco: os filtros por {@link FiltroTemplates#de} e o id por {@link IdTemplate#de}.
 */
@RestController
public class TemplatesController {

    private final ListarTemplatesUseCase listar;
    private final DetalharTemplateUseCase detalhar;

    public TemplatesController(ListarTemplatesUseCase listar, DetalharTemplateUseCase detalhar) {
        this.listar = listar;
        this.detalhar = detalhar;
    }

    @GetMapping("/templates-estruturais")
    public Pagina<TemplateResumo> listarEstruturais(
            @RequestParam(name = "situacao", required = false) String situacao,
            @RequestParam(name = "nome", required = false) String nome,
            @RequestParam(name = "page", required = false) String page,
            @RequestParam(name = "size", required = false) String size) {
        return listar.listar(TipoTemplate.ESTRUTURAL, FiltroTemplates.de(situacao, nome, page, size));
    }

    @GetMapping("/templates-variaveis")
    public Pagina<TemplateResumo> listarVariaveis(
            @RequestParam(name = "situacao", required = false) String situacao,
            @RequestParam(name = "nome", required = false) String nome,
            @RequestParam(name = "page", required = false) String page,
            @RequestParam(name = "size", required = false) String size) {
        return listar.listar(TipoTemplate.VARIAVEL, FiltroTemplates.de(situacao, nome, page, size));
    }

    @GetMapping("/templates-estruturais/{idTemplate}")
    public TemplateDetalhe<CampoEstrutural> detalharEstrutural(@PathVariable("idTemplate") String idTemplate) {
        return detalhar.detalharEstrutural(IdTemplate.de(idTemplate));
    }

    @GetMapping("/templates-variaveis/{idTemplate}")
    public TemplateDetalhe<CampoVariavel> detalharVariavel(@PathVariable("idTemplate") String idTemplate) {
        return detalhar.detalharVariavel(IdTemplate.de(idTemplate));
    }
}
