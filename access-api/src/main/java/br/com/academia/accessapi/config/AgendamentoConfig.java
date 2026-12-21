package br.com.academia.accessapi.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Liga o job das pendências (CMP-14); os testes desligam e chamam o job na hora certa. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "academia.agendamento.ativo", havingValue = "true", matchIfMissing = true)
public class AgendamentoConfig {
}
