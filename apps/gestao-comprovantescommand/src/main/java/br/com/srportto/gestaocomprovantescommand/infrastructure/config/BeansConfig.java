package br.com.srportto.gestaocomprovantescommand.infrastructure.config;

import br.com.srportto.gestaocomprovantescommand.application.usecase.AlterarModeloService;
import br.com.srportto.gestaocomprovantescommand.application.usecase.AlterarTemplateEstruturalService;
import br.com.srportto.gestaocomprovantescommand.application.usecase.AlterarTemplateVariavelService;
import br.com.srportto.gestaocomprovantescommand.application.usecase.ConsultarDisponibilidadeService;
import br.com.srportto.gestaocomprovantescommand.application.usecase.ConsultarRecursoEditavelService;
import br.com.srportto.gestaocomprovantescommand.application.usecase.ClonarModeloService;
import br.com.srportto.gestaocomprovantescommand.application.usecase.CriarCampoService;
import br.com.srportto.gestaocomprovantescommand.application.usecase.CriarModeloService;
import br.com.srportto.gestaocomprovantescommand.application.usecase.CriarTemplateService;
import br.com.srportto.gestaocomprovantescommand.application.usecase.EmitirComprovanteService;
import br.com.srportto.gestaocomprovantescommand.application.usecase.PublicarModeloService;
import br.com.srportto.gestaocomprovantescommand.application.usecase.SubstituirCamposTemplateEstruturalService;
import br.com.srportto.gestaocomprovantescommand.application.usecase.SubstituirCamposTemplateVariavelService;
import br.com.srportto.gestaocomprovantescommand.domain.model.campo.Campo;
import br.com.srportto.gestaocomprovantescommand.domain.model.comprovante.Comprovante;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.Modelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.DetalheTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.AlterarModeloUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.AlterarTemplateEstruturalUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.AlterarTemplateVariavelUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.ConsultarDisponibilidadeUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.ClonarModeloUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.ConsultarRecursoEditavelUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.PublicarModeloUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.CriarCampoUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.CriarModeloUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.CriarTemplateUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.EmitirComprovanteUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.SubstituirCamposTemplateUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Campos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.ChavesIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Comprovantes;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Modelos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.RepresentacaoCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesEstruturais;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesVariaveis;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;
import br.com.srportto.gestaocomprovantescommand.infrastructure.web.LimiteCorpoRequisicaoFilter;
import java.time.Clock;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

/**
 * Composição: liga os casos de uso (application, sem anotação de framework) às portas; é a camada que conhece o
 * Spring.
 */
@Configuration
public class BeansConfig {

    /** Relógio único dos casos de uso (datas de atualização no fuso do catálogo); substituível nos testes. */
    @Bean
    Clock relogio() {
        return Clock.system(ZoneId.of("America/Sao_Paulo"));
    }

    @Bean
    ConsultarDisponibilidadeUseCase consultarDisponibilidadeUseCase(
            @Value("${spring.application.name}") String nomeAplicacao) {
        return new ConsultarDisponibilidadeService(nomeAplicacao);
    }

    @Bean
    CriarCampoUseCase criarCampoUseCase(Transacao transacao, ChavesIdempotencia chaves, Campos campos,
            RepresentacaoCriacao<Campo> representacao) {
        return new CriarCampoService(transacao, chaves, campos, representacao);
    }

    @Bean
    CriarModeloUseCase criarModeloUseCase(Transacao transacao, ChavesIdempotencia chaves, Modelos modelos,
            TemplatesEstruturais estruturais, TemplatesVariaveis variaveis,
            RepresentacaoCriacao<Modelo> representacao) {
        return new CriarModeloService(transacao, chaves, modelos, estruturais, variaveis, representacao);
    }

    @Bean
    ClonarModeloUseCase clonarModeloUseCase(Transacao transacao, ChavesIdempotencia chaves, Modelos modelos,
            TemplatesEstruturais estruturais, TemplatesVariaveis variaveis,
            RepresentacaoCriacao<Modelo> representacao) {
        return new ClonarModeloService(transacao, chaves, modelos, estruturais, variaveis, representacao);
    }

    @Bean
    AlterarModeloUseCase alterarModeloUseCase(Transacao transacao, Modelos modelos,
            TemplatesEstruturais estruturais, TemplatesVariaveis variaveis, Clock relogio) {
        return new AlterarModeloService(transacao, modelos, estruturais, variaveis, relogio);
    }

    @Bean
    CriarTemplateUseCase criarTemplateEstruturalUseCase(Transacao transacao, ChavesIdempotencia chaves,
            TemplatesEstruturais estruturais, Campos campos,
            RepresentacaoCriacao<DetalheTemplate<TemplateEstrutural>> representacao) {
        return new CriarTemplateService<>(CriarTemplateService.ROTA_ESTRUTURAL, transacao, chaves, estruturais,
                campos, representacao);
    }

    @Bean
    CriarTemplateUseCase criarTemplateVariavelUseCase(Transacao transacao, ChavesIdempotencia chaves,
            TemplatesVariaveis variaveis, Campos campos,
            RepresentacaoCriacao<DetalheTemplate<TemplateVariavel>> representacao) {
        return new CriarTemplateService<>(CriarTemplateService.ROTA_VARIAVEL, transacao, chaves, variaveis,
                campos, representacao);
    }

    /** Publicação usa a mesma representação de modelo que a criação; o caso de uso troca o status para 200. */
    @Bean
    PublicarModeloUseCase publicarModeloUseCase(Transacao transacao, ChavesIdempotencia chaves, Modelos modelos,
            TemplatesEstruturais estruturais, TemplatesVariaveis variaveis, Campos campos, Clock relogio,
            RepresentacaoCriacao<Modelo> representacao) {
        return new PublicarModeloService(transacao, chaves, modelos, estruturais, variaveis, campos, relogio,
                representacao);
    }

    @Bean
    AlterarTemplateEstruturalUseCase alterarTemplateEstruturalUseCase(Transacao transacao,
            TemplatesEstruturais estruturais, Campos campos, Clock relogio) {
        return new AlterarTemplateEstruturalService(transacao, estruturais, campos, relogio);
    }

    @Bean
    AlterarTemplateVariavelUseCase alterarTemplateVariavelUseCase(Transacao transacao,
            TemplatesVariaveis variaveis, Campos campos, Clock relogio) {
        return new AlterarTemplateVariavelService(transacao, variaveis, campos, relogio);
    }

    @Bean
    SubstituirCamposTemplateUseCase<TemplateEstrutural> substituirCamposTemplateEstruturalUseCase(
            Transacao transacao, TemplatesEstruturais estruturais, Campos campos, Clock relogio) {
        return new SubstituirCamposTemplateEstruturalService(transacao, estruturais, campos, relogio);
    }

    @Bean
    SubstituirCamposTemplateUseCase<TemplateVariavel> substituirCamposTemplateVariavelUseCase(
            Transacao transacao, TemplatesVariaveis variaveis, Campos campos, Clock relogio) {
        return new SubstituirCamposTemplateVariavelService(transacao, variaveis, campos, relogio);
    }

    @Bean
    ConsultarRecursoEditavelUseCase consultarRecursoEditavelUseCase(Transacao transacao, Campos campos,
            Modelos modelos, TemplatesEstruturais estruturais, TemplatesVariaveis variaveis) {
        return new ConsultarRecursoEditavelService(transacao, campos, modelos, estruturais, variaveis);
    }

    /** Emissão de comprovante: idempotência, pré-condições do modelo e INSERT na mesma transação (design D5/D8). */
    @Bean
    EmitirComprovanteUseCase emitirComprovanteUseCase(Transacao transacao, ChavesIdempotencia chaves,
            Modelos modelos, TemplatesEstruturais estruturais, TemplatesVariaveis variaveis, Campos campos,
            Comprovantes comprovantes, RepresentacaoCriacao<Comprovante> representacao) {
        return new EmitirComprovanteService(transacao, chaves, modelos, estruturais, variaveis, campos,
                comprovantes, representacao);
    }

    /** Limite do corpo de toda requisição (JSON incluso): acima dele, 413 antes do controller. */
    @Bean
    LimiteCorpoRequisicaoFilter limiteCorpoRequisicaoFilter(@Value("${app.http.limite-corpo}") DataSize limite) {
        return new LimiteCorpoRequisicaoFilter(limite);
    }
}
