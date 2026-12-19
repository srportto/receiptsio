package br.com.srportto.gestaocomprovantesquery.infrastructure.config;

import br.com.srportto.gestaocomprovantesquery.application.usecase.DetalharModeloService;
import br.com.srportto.gestaocomprovantesquery.application.usecase.DetalharTemplateService;
import br.com.srportto.gestaocomprovantesquery.application.usecase.ListarCamposService;
import br.com.srportto.gestaocomprovantesquery.application.usecase.ListarComprovantesService;
import br.com.srportto.gestaocomprovantesquery.application.usecase.ListarModelosService;
import br.com.srportto.gestaocomprovantesquery.application.usecase.ListarTemplatesService;
import br.com.srportto.gestaocomprovantesquery.domain.port.in.DetalharModeloUseCase;
import br.com.srportto.gestaocomprovantesquery.domain.port.in.DetalharTemplateUseCase;
import br.com.srportto.gestaocomprovantesquery.domain.port.in.ListarCamposUseCase;
import br.com.srportto.gestaocomprovantesquery.domain.port.in.ListarComprovantesUseCase;
import br.com.srportto.gestaocomprovantesquery.domain.port.in.ListarModelosUseCase;
import br.com.srportto.gestaocomprovantesquery.domain.port.in.ListarTemplatesUseCase;
import br.com.srportto.gestaocomprovantesquery.domain.port.out.CatalogoCampos;
import br.com.srportto.gestaocomprovantesquery.domain.port.out.CatalogoModelos;
import br.com.srportto.gestaocomprovantesquery.domain.port.out.CatalogoTemplates;
import br.com.srportto.gestaocomprovantesquery.domain.port.out.Comprovantes;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Composição: liga os casos de uso (application) às portas; é a camada que conhece o Spring. */
@Configuration
public class BeansConfig {

    @Bean
    ListarModelosUseCase listarModelosUseCase(CatalogoModelos catalogo) {
        return new ListarModelosService(catalogo);
    }

    @Bean
    DetalharModeloUseCase detalharModeloUseCase(CatalogoModelos catalogo) {
        return new DetalharModeloService(catalogo);
    }

    @Bean
    ListarCamposUseCase listarCamposUseCase(CatalogoCampos catalogo) {
        return new ListarCamposService(catalogo);
    }

    @Bean
    ListarTemplatesUseCase listarTemplatesUseCase(CatalogoTemplates catalogo) {
        return new ListarTemplatesService(catalogo);
    }

    @Bean
    DetalharTemplateUseCase detalharTemplateUseCase(CatalogoTemplates catalogo) {
        return new DetalharTemplateService(catalogo);
    }

    @Bean
    ListarComprovantesUseCase listarComprovantesUseCase(Comprovantes comprovantes) {
        return new ListarComprovantesService(comprovantes);
    }
}
