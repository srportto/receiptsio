package br.com.srportto.gestaocomprovantesquery.application.usecase;

import br.com.srportto.gestaocomprovantesquery.domain.model.ComprovanteResumo;
import br.com.srportto.gestaocomprovantesquery.domain.model.ConsultaComprovantes;
import br.com.srportto.gestaocomprovantesquery.domain.model.Pagina;
import br.com.srportto.gestaocomprovantesquery.domain.port.in.ListarComprovantesUseCase;
import br.com.srportto.gestaocomprovantesquery.domain.port.out.Comprovantes;

/** Caso de uso sem anotação de framework; o bean é declarado em {@code infrastructure/config}. */
public class ListarComprovantesService implements ListarComprovantesUseCase {

    private final Comprovantes comprovantes;

    public ListarComprovantesService(Comprovantes comprovantes) {
        this.comprovantes = comprovantes;
    }

    @Override
    public Pagina<ComprovanteResumo> listar(ConsultaComprovantes consulta) {
        return comprovantes.listar(consulta);
    }
}