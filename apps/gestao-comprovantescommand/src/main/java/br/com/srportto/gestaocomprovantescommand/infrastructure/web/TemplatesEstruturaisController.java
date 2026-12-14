package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.ListaAssociacoes;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AlteracaoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.NovoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.DetalheTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.EntradaAssociacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.AlterarTemplateEstruturalUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.ConsultarRecursoEditavelUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.CriarTemplateUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.SubstituirCamposTemplateUseCase;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** POST, GET, PATCH (merge patch) e PUT …/campos de /templates-estruturais. */
@RestController
@RequestMapping("/templates-estruturais")
class TemplatesEstruturaisController {

    static final Set<String> PROPRIEDADES_TEMPLATE = Set.of("nome", "descricao");
    /** Criação aceita a origem da cópia; a alteração não (design D3): cada rota tem o seu conjunto. */
    static final Set<String> PROPRIEDADES_CRIACAO = Set.of("nome", "descricao", "idTemplateOrigem");
    private static final Set<String> PROPRIEDADES_ITEM =
            Set.of("idCampo", "ordem", "aceitaNuloVazio", "posicaoIndexador", "descricaoCampoTemplate");

    private final CriarTemplateUseCase criarTemplate;
    private final AlterarTemplateEstruturalUseCase alterarTemplate;
    private final SubstituirCamposTemplateUseCase<TemplateEstrutural> substituirCampos;
    private final ConsultarRecursoEditavelUseCase consultar;

    TemplatesEstruturaisController(@Qualifier("criarTemplateEstruturalUseCase") CriarTemplateUseCase criarTemplate,
            AlterarTemplateEstruturalUseCase alterarTemplate,
            SubstituirCamposTemplateUseCase<TemplateEstrutural> substituirCampos,
            ConsultarRecursoEditavelUseCase consultar) {
        this.criarTemplate = criarTemplate;
        this.alterarTemplate = alterarTemplate;
        this.substituirCampos = substituirCampos;
        this.consultar = consultar;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> criar(@RequestHeader(value = "Idempotency-Key", required = false) String chave,
            @RequestBody JsonNode corpo) {
        var json = CorpoJson.de(corpo, PROPRIEDADES_CRIACAO);
        json.recusarNula("idTemplateOrigem");
        var comando = new CriarTemplateUseCase.Comando(chave, json.texto("nome"), json.texto("descricao"),
                json.texto("idTemplateOrigem"));
        json.confirmar(v -> {
            CorpoJson.validarChave(v, comando.idempotencyKey());
            NovoTemplate.de(v, comando.nome(), comando.descricao(), comando.idTemplateOrigem());
        });
        return Cabecalhos.criacao(criarTemplate.criar(comando));
    }

    @GetMapping("/{idTemplate}")
    ResponseEntity<Representacoes.TemplateEstruturalJson> consultar(@PathVariable String idTemplate) {
        return resposta(consultar.templateEstrutural(idTemplate));
    }

    @PatchMapping(path = "/{idTemplate}", consumes = Cabecalhos.MERGE_PATCH_JSON)
    ResponseEntity<Representacoes.TemplateEstruturalJson> alterar(@PathVariable String idTemplate,
            @RequestHeader(value = "If-Match", required = false) String ifMatch, @RequestBody JsonNode corpo) {
        long versaoEsperada = Cabecalhos.versaoDoIfMatch(ifMatch);
        var json = CorpoJson.de(corpo, PROPRIEDADES_TEMPLATE);
        var comando = new AlterarTemplateEstruturalUseCase.Comando(idTemplate, versaoEsperada,
                json.alteracao("nome"), json.alteracao("descricao"));
        json.confirmar(v -> {
            v.valor("idTemplate", () -> IdTemplate.de(idTemplate));
            AlteracaoTemplate.de(v, comando.nome(), comando.descricao());
        });
        return resposta(alterarTemplate.alterar(comando));
    }

    @PutMapping(path = "/{idTemplate}/campos", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Representacoes.TemplateEstruturalJson> substituirCampos(@PathVariable String idTemplate,
            @RequestHeader(value = "If-Match", required = false) String ifMatch, @RequestBody JsonNode corpo) {
        long versaoEsperada = Cabecalhos.versaoDoIfMatch(ifMatch);
        var json = CorpoJson.de(corpo, Set.of("campos"));
        List<CorpoJson> itens = json.lista("campos", PROPRIEDADES_ITEM);
        List<EntradaAssociacao> entradas = itens == null ? null : itens.stream()
                .map(item -> new EntradaAssociacao(item.longo("idCampo"), item.inteiro("ordem"),
                        item.booleano("aceitaNuloVazio"), item.inteiro("posicaoIndexador"),
                        item.texto("descricaoCampoTemplate")))
                .toList();
        json.confirmar(v -> {
            v.valor("idTemplate", () -> IdTemplate.de(idTemplate));
            ListaAssociacoes.estrutural(v, entradas);
        });
        return resposta(substituirCampos.substituir(
                new SubstituirCamposTemplateUseCase.Comando(idTemplate, versaoEsperada, entradas)));
    }

    private static ResponseEntity<Representacoes.TemplateEstruturalJson> resposta(
            DetalheTemplate<TemplateEstrutural> detalhe) {
        return Cabecalhos.comEtag(detalhe.template().versaoControle(),
                Representacoes.TemplateEstruturalJson.de(detalhe));
    }
}
