package br.com.srportto.gestaocomprovantescommand.domain.port.in;

import br.com.srportto.gestaocomprovantescommand.domain.model.Disponibilidade;

/** Porta de entrada (driving port): o adapter web chama isto, nunca o service concreto. */
public interface ConsultarDisponibilidadeUseCase {

    Disponibilidade consultar();
}
