package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.AlteracaoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.NovoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.Modelo;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.AlterarModeloUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.ConsultarRecursoEditavelUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.CriarModeloUseCase;
import java.util.Set;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** POST /modelos, GET e PATCH (JSON Merge Patch) de /modelos/{idModelo}/versoes/{versao}. */
@RestController
@RequestMapping("/modelos")
class ModelosController {

    private static final Set<String> PROPRIEDADES_CRIACAO =
            Set.of("idModelo", "versao", "descricao", "idTemplateEstrutural", "idTemplateVariavel");
    private static final Set<String> PROPRIEDADES_ALTERACAO =
            Set.of("descricao", "idTemplateEstrutural", "idTemplateVariavel");

    private final CriarModeloUseCase criarModelo;
    private final AlterarModeloUseCase alterarModelo;
    private final ConsultarRecursoEditavelUseCase consultar;

    ModelosController(CriarModeloUseCase criarModelo, AlterarModeloUseCase alterarModelo,
            ConsultarRecursoEditavelUseCase consultar) {
        this.criarModelo = criarModelo;
        this.alterarModelo = alterarModelo;
        this.consultar = consultar;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> criar(@RequestHeader(value = "Idempotency-Key", required = false) String chave,
            @RequestBody JsonNode corpo) {
        var json = CorpoJson.de(corpo, PROPRIEDADES_CRIACAO);
        var comando = new CriarModeloUseCase.Comando(chave, json.texto("idModelo"), json.inteiro("versao"),
                json.texto("descricao"), json.texto("idTemplateEstrutural"), json.texto("idTemplateVariavel"));
        json.confirmar(v -> {
            CorpoJson.validarChave(v, comando.idempotencyKey());
            NovoModelo.de(v, comando.idModelo(), comando.versao(), comando.descricao(),
                    comando.idTemplateEstrutural(), comando.idTemplateVariavel());
        });
        return Cabecalhos.criacao(criarModelo.criar(comando));
    }

    @GetMapping("/{idModelo}/versoes/{versao}")
    ResponseEntity<Representacoes.ModeloJson> consultar(@PathVariable String idModelo, @PathVariable String versao) {
        Modelo modelo = consultar.modelo(idModelo, Cabecalhos.inteiroDoPath("versao", versao));
        return Cabecalhos.comEtag(modelo.versaoControle(), Representacoes.ModeloJson.de(modelo));
    }

    @PatchMapping(path = "/{idModelo}/versoes/{versao}", consumes = Cabecalhos.MERGE_PATCH_JSON)
    ResponseEntity<Representacoes.ModeloJson> alterar(@PathVariable String idModelo, @PathVariable String versao,
            @RequestHeader(value = "If-Match", required = false) String ifMatch, @RequestBody JsonNode corpo) {
        long versaoEsperada = Cabecalhos.versaoDoIfMatch(ifMatch);
        var json = CorpoJson.de(corpo, PROPRIEDADES_ALTERACAO);
        var comando = new AlterarModeloUseCase.Comando(idModelo, Cabecalhos.inteiroDoPath("versao", versao),
                versaoEsperada, json.alteracao("descricao"), json.alteracao("idTemplateEstrutural"),
                json.alteracao("idTemplateVariavel"));
        json.confirmar(v -> {
            ChaveModelo.de(v, comando.idModelo(), comando.versao());
            AlteracaoModelo.de(v, comando.descricao(), comando.idTemplateEstrutural(), comando.idTemplateVariavel());
        });
        Modelo alterado = alterarModelo.alterar(comando);
        return Cabecalhos.comEtag(alterado.versaoControle(), Representacoes.ModeloJson.de(alterado));
    }
}
