package br.com.srportto.gestaocomprovantesquery.infrastructure.web;

import br.com.srportto.gestaocomprovantesquery.domain.model.CampoResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.FiltroCampos;
import br.com.srportto.gestaocomprovantesquery.domain.model.Pagina;
import br.com.srportto.gestaocomprovantesquery.domain.port.in.ListarCamposUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Adaptador de entrada REST da listagem de campos, somente leitura. O contrato está em
 * {@code docs/contratos-rest/gestao-comprovantesquery/openapi.yaml}.
 *
 * <p>Os parâmetros chegam como texto e a validação é do domínio ({@link FiltroCampos#de}), antes de qualquer consulta.
 */
@RestController
public class CamposController {

    private final ListarCamposUseCase listar;

    public CamposController(ListarCamposUseCase listar) {
        this.listar = listar;
    }

    @GetMapping("/campos")
    public Pagina<CampoResumo> listar(
            @RequestParam(name = "nome", required = false) String nome,
            @RequestParam(name = "tipoDado", required = false) String tipoDado,
            @RequestParam(name = "page", required = false) String page,
            @RequestParam(name = "size", required = false) String size) {
        return listar.listar(FiltroCampos.de(nome, tipoDado, page, size));
    }
}
