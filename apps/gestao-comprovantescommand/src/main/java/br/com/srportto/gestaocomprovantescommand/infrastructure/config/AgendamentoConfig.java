package br.com.srportto.gestaocomprovantescommand.infrastructure.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Liga as tarefas agendadas (expurgo das chaves de idempotência). */
@Configuration
@EnableScheduling
public class AgendamentoConfig {
}
