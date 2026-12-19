package br.com.srportto.gestaocomprovantesquery.infrastructure.web;

import br.com.srportto.gestaocomprovantesquery.domain.model.ComprovanteResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.ConsultaComprovantes;
import br.com.srportto.gestaocomprovantesquery.domain.model.Pagina;
import br.com.srportto.gestaocomprovantesquery.domain.port.in.ListarComprovantesUseCase;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Adaptador de entrada REST, somente leitura. O contrato está em
 * {@code docs/contratos-rest/gestao-comprovantesquery/openapi.yaml}; aqui não há anotação de contrato.
 *
 * <p>Os parâmetros chegam como texto para que a validação (e o 400 com todos os erros juntos) seja do domínio, e
 * não da conversão de tipos do Spring. A entrada é estrita: todo parâmetro de consulta fora do contrato vira erro
 * (o domínio acumula), em vez de ser ignorado em silêncio. Os registros de domínio têm os mesmos nomes do contrato
 * e são serializados diretamente em camelCase.
 */
@RestController
public class ComprovantesController {

    /** Os únicos parâmetros de consulta que o contrato define para GET /comprovantes. */
    private static final Set<String> PARAMETROS_PERMITIDOS = Set.of(
            "indexador1", "indexador2", "indexador3", "indexador4", "indexador5", "page", "size");

    private final ListarComprovantesUseCase listar;

    public ComprovantesController(ListarComprovantesUseCase listar) {
        this.listar = listar;
    }

    @GetMapping("/comprovantes")
    public Pagina<ComprovanteResumo> listar(HttpServletRequest pedido,
            @RequestParam(name = "indexador1", required = false) String indexador1,
            @RequestParam(name = "indexador2", required = false) String indexador2,
            @RequestParam(name = "indexador3", required = false) String indexador3,
            @RequestParam(name = "indexador4", required = false) String indexador4,
            @RequestParam(name = "indexador5", required = false) String indexador5,
            @RequestParam(name = "page", required = false) String page,
            @RequestParam(name = "size", required = false) String size) {
        return listar.listar(ConsultaComprovantes.de(indexador1, indexador2, indexador3, indexador4, indexador5,
                page, size, desconhecidos(pedido), repetidos(pedido)));
    }

    /**
     * Parâmetros do contrato informados mais de uma vez, em ordem de nome. O Spring juntaria os valores por vírgula
     * e a busca devolveria vazio, o que o cliente leria como "não existe": aqui vira erro.
     */
    private static List<String> repetidos(HttpServletRequest pedido) {
        var nomes = new ArrayList<>(PARAMETROS_PERMITIDOS);
        Collections.sort(nomes);
        return nomes.stream()
                .filter(nome -> {
                    String[] valores = pedido.getParameterValues(nome);
                    return valores != null && valores.length > 1;
                })
                .toList();
    }

    /** Coleta os parâmetros de consulta fora do contrato, ordenados pelo nome para a resposta não depender da enumeração do container. */
    private static List<String> desconhecidos(HttpServletRequest pedido) {
        var nomes = new ArrayList<String>();
        pedido.getParameterNames().asIterator().forEachRemaining(
                nome -> {
                    if (!PARAMETROS_PERMITIDOS.contains(nome)) {
                        nomes.add(nome);
                    }
                });
        Collections.sort(nomes);
        return nomes;
    }
}