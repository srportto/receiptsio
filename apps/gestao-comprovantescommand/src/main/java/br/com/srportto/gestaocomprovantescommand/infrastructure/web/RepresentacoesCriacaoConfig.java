package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import br.com.srportto.gestaocomprovantescommand.domain.model.campo.Campo;
import br.com.srportto.gestaocomprovantescommand.domain.model.comprovante.Comprovante;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.Modelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.DetalheTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.RepresentacaoCriacao;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

/**
 * Representações das respostas de criação (porta {@link RepresentacaoCriacao}): o caso de uso as chama dentro da
 * transação e grava o resultado junto da chave de idempotência, para o replay devolver exatamente a mesma resposta.
 */
@Configuration
class RepresentacoesCriacaoConfig {

    private static final int CRIADO = 201;

    @Bean
    RepresentacaoCriacao<Campo> representacaoCampo(JsonMapper json) {
        // campo não tem ETag no contrato (não há alteração de campo nesta versão)
        return campo -> new RespostaCriacao(CRIADO, "/campos/" + campo.idCampo(), null,
                json.writeValueAsString(Representacoes.CampoJson.de(campo)));
    }

    @Bean
    RepresentacaoCriacao<Modelo> representacaoModelo(JsonMapper json) {
        return modelo -> new RespostaCriacao(CRIADO, "/modelos/" + modelo.chave().idModelo() + "/versoes/"
                + modelo.chave().versao().valor(), Cabecalhos.etag(modelo.versaoControle()),
                json.writeValueAsString(Representacoes.ModeloJson.de(modelo)));
    }

    @Bean
    RepresentacaoCriacao<Comprovante> representacaoComprovante(JsonMapper json) {
        // comprovante é imutável e não tem alteração na API: o contrato não traz ETag para ele
        return comprovante -> new RespostaCriacao(CRIADO, "/comprovantes/" + comprovante.idComprovante(), null,
                json.writeValueAsString(Representacoes.ComprovanteEmitidoJson.de(comprovante)));
    }

    /** Vazio (sem origem) ou com os campos copiados: o detalhe traz os campos referenciados, com nome e tipo. */
    @Bean
    RepresentacaoCriacao<DetalheTemplate<TemplateEstrutural>> representacaoTemplateEstrutural(JsonMapper json) {
        return detalhe -> new RespostaCriacao(CRIADO, "/templates-estruturais/" + detalhe.template().idTemplate(),
                Cabecalhos.etag(detalhe.template().versaoControle()),
                json.writeValueAsString(Representacoes.TemplateEstruturalJson.de(detalhe)));
    }

    @Bean
    RepresentacaoCriacao<DetalheTemplate<TemplateVariavel>> representacaoTemplateVariavel(JsonMapper json) {
        return detalhe -> new RespostaCriacao(CRIADO, "/templates-variaveis/" + detalhe.template().idTemplate(),
                Cabecalhos.etag(detalhe.template().versaoControle()),
                json.writeValueAsString(Representacoes.TemplateVariavelJson.de(detalhe)));
    }
}
