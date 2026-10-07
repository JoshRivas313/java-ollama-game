package com.localagent.adapter.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Consultas simultáneas al modelo: agent.concurrency.* (AGENT_MAX_CONCURRENT, AGENT_QUEUE_WAIT).
 * Un modelo local atiende una consulta cada vez; el resto espera {@code queueWait} y luego recibe un 429.
 */
@ConfigurationProperties(prefix = "agent.concurrency")
public record AgentConcurrencyProperties(@DefaultValue("1") int maxConcurrent,
                                         @DefaultValue("2s") Duration queueWait) {
}
