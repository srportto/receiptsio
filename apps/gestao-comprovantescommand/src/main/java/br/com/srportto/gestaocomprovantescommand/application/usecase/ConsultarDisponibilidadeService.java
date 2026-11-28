package br.com.srportto.gestaocomprovantescommand.application.usecase;

import br.com.srportto.gestaocomprovantescommand.domain.model.Disponibilidade;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.ConsultarDisponibilidadeUseCase;

/** Caso de uso sem anotação de framework; o bean é declarado em {@code infrastructure/config}. */
public class ConsultarDisponibilidadeService implements ConsultarDisponibilidadeUseCase {

    private final String nomeAplicacao;

    public ConsultarDisponibilidadeService(String nomeAplicacao) {
        this.nomeAplicacao = nomeAplicacao;
    }

    @Override
    public Disponibilidade consultar() {
        return Disponibilidade.disponivel(nomeAplicacao);
    }
}
