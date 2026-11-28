package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import br.com.srportto.gestaocomprovantescommand.domain.model.Disponibilidade;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.ConsultarDisponibilidadeUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Smoke test funcional. NÃO é probe: as probes são /actuator/health/liveness e /actuator/health/readiness. */
@RestController
public class DisponibilidadeController {

    private final ConsultarDisponibilidadeUseCase consultarDisponibilidade;

    public DisponibilidadeController(ConsultarDisponibilidadeUseCase consultarDisponibilidade) {
        this.consultarDisponibilidade = consultarDisponibilidade;
    }

    @GetMapping("/disponibilidade")
    public Disponibilidade disponibilidade() {
        return consultarDisponibilidade.consultar();
    }
}
