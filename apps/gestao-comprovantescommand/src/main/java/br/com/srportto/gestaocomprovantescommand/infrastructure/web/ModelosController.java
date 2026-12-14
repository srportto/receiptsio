package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.AlteracaoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.ClonagemModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.NovoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.Modelo;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.AlterarModeloUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.ClonarModeloUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.ConsultarRecursoEditavelUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.PublicarModeloUseCase;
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

    /** Sem "versao": a versão é decidida pelo servidor (1 para idModelo novo); mandá-la é propriedade desconhecida. */
    private static final Set<String> PROPRIEDADES_CRIACAO =
            Set.of("idModelo", "descricao", "idTemplateEstrutural", "idTemplateVariavel");
    private static final Set<String> PROPRIEDADES_ALTERACAO =
            Set.of("descricao", "idTemplateEstrutural", "idTemplateVariavel");
    private static final Set<String> PROPRIEDADES_CLONAGEM =
            Set.of("descricao", "idTemplateEstrutural", "idTemplateVariavel");

    private final CriarModeloUseCase criarModelo;
    private final AlterarModeloUseCase alterarModelo;
    private final ConsultarRecursoEditavelUseCase consultar;
    private final ClonarModeloUseCase clonarModelo;
    private final PublicarModeloUseCase publicarModelo;

    ModelosController(CriarModeloUseCase criarModelo, AlterarModeloUseCase alterarModelo,
            ConsultarRecursoEditavelUseCase consultar, ClonarModeloUseCase clonarModelo,
            PublicarModeloUseCase publicarModelo) {
        this.criarModelo = criarModelo;
        this.alterarModelo = alterarModelo;
        this.consultar = consultar;
        this.clonarModelo = clonarModelo;
        this.publicarModelo = publicarModelo;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> criar(@RequestHeader(value = "Idempotency-Key", required = false) String chave,
            @RequestBody JsonNode corpo) {
        var json = CorpoJson.de(corpo, PROPRIEDADES_CRIACAO);
        var comando = new CriarModeloUseCase.Comando(chave, json.texto("idModelo"), json.texto("descricao"),
                json.texto("idTemplateEstrutural"), json.texto("idTemplateVariavel"));
        json.confirmar(v -> {
            CorpoJson.validarChave(v, comando.idempotencyKey());
            NovoModelo.de(v, comando.idModelo(), comando.descricao(),
                    comando.idTemplateEstrutural(), comando.idTemplateVariavel());
        });
        return Cabecalhos.criacao(criarModelo.criar(comando));
    }

    /**
     * Clone como nova versão (design D4). O corpo é opcional: sem ele (ou {@code {}}) o modelo novo herda a descrição
     * da origem. Nenhuma propriedade aceita {@code null} (400, inclusive {@code descricao}). Ordem das recusas: 400
     * (cabeçalho, path, corpo), 404 (origem), 422 (versões esgotadas), 503.
     */
    @PostMapping(path = "/{idModelo}/versoes/{versao}/clones", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> clonar(@PathVariable String idModelo, @PathVariable String versao,
            @RequestHeader(value = "Idempotency-Key", required = false) String chave,
            @RequestBody(required = false) JsonNode corpo) {
        int numeroVersao = Cabecalhos.inteiroDoPath("versao", versao);
        var json = CorpoJson.opcional(corpo, PROPRIEDADES_CLONAGEM);
        // null explícito é 400 em descricao e nos ids de template (design D2): ausente herda ou copia da origem, nulo não
        json.recusarNula("descricao");
        json.recusarNula("idTemplateEstrutural");
        json.recusarNula("idTemplateVariavel");
        var comando = new ClonarModeloUseCase.Comando(chave, idModelo, numeroVersao, json.texto("descricao"),
                json.texto("idTemplateEstrutural"), json.texto("idTemplateVariavel"));
        json.confirmar(v -> {
            CorpoJson.validarChave(v, comando.idempotencyKey());
            ChaveModelo.de(v, comando.idModelo(), comando.versao());
            ClonagemModelo.de(v, comando.descricao(), comando.idTemplateEstrutural(), comando.idTemplateVariavel());
        });
        return Cabecalhos.criacao(clonarModelo.clonar(comando));
    }

    /**
     * Publicação (design D3), sem corpo. Ordem das recusas: 400 (path), 428 (If-Match ausente), 400 (If-Match ou
     * Idempotency-Key malformados), 404, 409 (não RASCUNHO), 412 (versão), 422 (pré-condições), 409 (trigger), 503.
     * O replay de uma chave concluída devolve a resposta gravada antes de qualquer checagem de ETag.
     */
    @PostMapping("/{idModelo}/versoes/{versao}/publicacao")
    ResponseEntity<String> publicar(@PathVariable String idModelo, @PathVariable String versao,
            @RequestHeader(value = "Idempotency-Key", required = false) String chave,
            @RequestHeader(value = "If-Match", required = false) String ifMatch) {
        int numeroVersao = Cabecalhos.inteiroDoPath("versao", versao);
        long versaoEsperada = Cabecalhos.versaoDoIfMatch(ifMatch);
        return Cabecalhos.criacao(publicarModelo.publicar(
                new PublicarModeloUseCase.Comando(chave, idModelo, numeroVersao, versaoEsperada)));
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
