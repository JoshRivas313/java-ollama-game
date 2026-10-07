package com.localagent.adapter.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Consultas simultáneas al modelo: agent.concurrency.* (AGENT_MAX_CONCURRENT, AGENT_QUEUE_WAIT).
 * Un modelo local atiende una consulta cada vez; el resto espera {@code queueWait} y luego recibe un 429.
 */
@Validated
@ConfigurationProperties(prefix = "agent.concurrency")
public record AgentConcurrencyProperties(
        @DefaultValue("1") @Min(value = 1, message = "debe ser al menos 1") int maxConcurrent,
        @DefaultValue("2s") @NotNull @DurationMin(nanos = 0, message = "no puede ser negativa") Duration queueWait) {
}
