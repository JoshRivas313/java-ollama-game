package com.localagent.adapter.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;

/** Modelos que el cliente puede elegir por consulta: agent.models.allowed (variable AGENT_ALLOWED_MODELS). */
@ConfigurationProperties(prefix = "agent.models")
public record AgentModelProperties(@DefaultValue({"gemma4:e2b", "gemma4:e4b"}) List<String> allowed) {
}
