package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import br.com.srportto.gestaocomprovantescommand.domain.model.template.AlteracaoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.ListaAssociacoes;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.NovoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.DetalheTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.EntradaAssociacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.AlterarTemplateVariavelUseCase;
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

/** POST, GET, PATCH (merge patch) e PUT …/campos de /templates-variaveis (item sem posicaoIndexador). */
@RestController
@RequestMapping("/templates-variaveis")
class TemplatesVariaveisController {

    // posicaoIndexador não existe no item do template variável: enviá-la é propriedade desconhecida (400)
    private static final Set<String> PROPRIEDADES_ITEM =
            Set.of("idCampo", "ordem", "aceitaNuloVazio", "descricaoCampoTemplate");

    private final CriarTemplateUseCase criarTemplate;
    private final AlterarTemplateVariavelUseCase alterarTemplate;
    private final SubstituirCamposTemplateUseCase<TemplateVariavel> substituirCampos;
    private final ConsultarRecursoEditavelUseCase consultar;

    TemplatesVariaveisController(@Qualifier("criarTemplateVariavelUseCase") CriarTemplateUseCase criarTemplate,
            AlterarTemplateVariavelUseCase alterarTemplate,
            SubstituirCamposTemplateUseCase<TemplateVariavel> substituirCampos,
            ConsultarRecursoEditavelUseCase consultar) {
        this.criarTemplate = criarTemplate;
        this.alterarTemplate = alterarTemplate;
        this.substituirCampos = substituirCampos;
        this.consultar = consultar;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> criar(@RequestHeader(value = "Idempotency-Key", required = false) String chave,
            @RequestBody JsonNode corpo) {
        var json = CorpoJson.de(corpo, TemplatesEstruturaisController.PROPRIEDADES_CRIACAO);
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
    ResponseEntity<Representacoes.TemplateVariavelJson> consultar(@PathVariable String idTemplate) {
        return resposta(consultar.templateVariavel(idTemplate));
    }

    @PatchMapping(path = "/{idTemplate}", consumes = Cabecalhos.MERGE_PATCH_JSON)
    ResponseEntity<Representacoes.TemplateVariavelJson> alterar(@PathVariable String idTemplate,
            @RequestHeader(value = "If-Match", required = false) String ifMatch, @RequestBody JsonNode corpo) {
        long versaoEsperada = Cabecalhos.versaoDoIfMatch(ifMatch);
        var json = CorpoJson.de(corpo, TemplatesEstruturaisController.PROPRIEDADES_TEMPLATE);
        var comando = new AlterarTemplateVariavelUseCase.Comando(idTemplate, versaoEsperada,
                json.alteracao("nome"), json.alteracao("descricao"));
        json.confirmar(v -> {
            v.valor("idTemplate", () -> IdTemplate.de(idTemplate));
            AlteracaoTemplate.de(v, comando.nome(), comando.descricao());
        });
        return resposta(alterarTemplate.alterar(comando));
    }

    @PutMapping(path = "/{idTemplate}/campos", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Representacoes.TemplateVariavelJson> substituirCampos(@PathVariable String idTemplate,
            @RequestHeader(value = "If-Match", required = false) String ifMatch, @RequestBody JsonNode corpo) {
        long versaoEsperada = Cabecalhos.versaoDoIfMatch(ifMatch);
        var json = CorpoJson.de(corpo, Set.of("campos"));
        List<CorpoJson> itens = json.lista("campos", PROPRIEDADES_ITEM);
        List<EntradaAssociacao> entradas = itens == null ? null : itens.stream()
                .map(item -> new EntradaAssociacao(item.longo("idCampo"), item.inteiro("ordem"),
                        item.booleano("aceitaNuloVazio"), null, item.texto("descricaoCampoTemplate")))
                .toList();
        json.confirmar(v -> {
            v.valor("idTemplate", () -> IdTemplate.de(idTemplate));
            ListaAssociacoes.variavel(v, entradas);
        });
        return resposta(substituirCampos.substituir(
                new SubstituirCamposTemplateUseCase.Comando(idTemplate, versaoEsperada, entradas)));
    }

    private static ResponseEntity<Representacoes.TemplateVariavelJson> resposta(
            DetalheTemplate<TemplateVariavel> detalhe) {
        return Cabecalhos.comEtag(detalhe.template().versaoControle(),
                Representacoes.TemplateVariavelJson.de(detalhe));
    }
}
