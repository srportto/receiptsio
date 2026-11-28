package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import br.com.srportto.gestaocomprovantescommand.domain.model.campo.NovoCampo;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.ConsultarRecursoEditavelUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.CriarCampoUseCase;
import java.util.Set;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** POST /campos e GET /campos/{idCampo} (o campo não tem ETag: não há alteração de campo nesta versão). */
@RestController
@RequestMapping("/campos")
class CamposController {

    private static final Set<String> PROPRIEDADES = Set.of("nomeCampo", "tipoDado", "descricaoBase");

    private final CriarCampoUseCase criarCampo;
    private final ConsultarRecursoEditavelUseCase consultar;

    CamposController(CriarCampoUseCase criarCampo, ConsultarRecursoEditavelUseCase consultar) {
        this.criarCampo = criarCampo;
        this.consultar = consultar;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> criar(@RequestHeader(value = "Idempotency-Key", required = false) String chave,
            @RequestBody JsonNode corpo) {
        var json = CorpoJson.de(corpo, PROPRIEDADES);
        var comando = new CriarCampoUseCase.Comando(chave, json.texto("nomeCampo"), json.texto("tipoDado"),
                json.texto("descricaoBase"));
        json.confirmar(v -> {
            CorpoJson.validarChave(v, comando.idempotencyKey());
            NovoCampo.de(v, comando.nomeCampo(), comando.tipoDado(), comando.descricaoBase());
        });
        return Cabecalhos.criacao(criarCampo.criar(comando));
    }

    @GetMapping("/{idCampo}")
    Representacoes.CampoJson consultar(@PathVariable String idCampo) {
        return Representacoes.CampoJson.de(consultar.campo(Cabecalhos.numeroDoPath("idCampo", idCampo)));
    }
}
