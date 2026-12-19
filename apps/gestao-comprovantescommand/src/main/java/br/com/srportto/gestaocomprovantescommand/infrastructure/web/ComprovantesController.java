package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.EmitirComprovanteUseCase;
import java.util.Set;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * POST /comprovantes: emissão de comprovante a partir de um modelo ATIVO. O corpo traz o par (idModelo, versao) do
 * modelo e os valores; a situação do modelo é conferida pelo caso de uso (404 se o par não existe, 409 se não está
 * ATIVO). Entrada estrita: propriedade fora de {idModelo, versao, valores} é 400.
 */
@RestController
@RequestMapping("/comprovantes")
class ComprovantesController {

    /** A versão do modelo é enviada pelo cliente (escolhe a versão ativa que quer usar); nada além disso entra no corpo. */
    private static final Set<String> PROPRIEDADES_EMISSAO = Set.of("idModelo", "versao", "valores");

    private final EmitirComprovanteUseCase emitirComprovante;

    ComprovantesController(EmitirComprovanteUseCase emitirComprovante) {
        this.emitirComprovante = emitirComprovante;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> criar(@RequestHeader(value = "Idempotency-Key", required = false) String chave,
            @RequestBody JsonNode corpo) {
        var json = CorpoJson.de(corpo, PROPRIEDADES_EMISSAO);
        var comando = new EmitirComprovanteUseCase.Comando(chave, json.texto("idModelo"), json.inteiro("versao"),
                json.valores("valores"));
        json.confirmar(v -> {
            CorpoJson.validarChave(v, comando.idempotencyKey());
            ChaveModelo.de(v, comando.idModelo(), comando.versao());
        });
        return Cabecalhos.criacao(emitirComprovante.emitir(comando));
    }
}