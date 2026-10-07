package com.localagent.adapter.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.util.List;

/** Modelos que el cliente puede elegir por consulta: agent.models.allowed (variable AGENT_ALLOWED_MODELS). */
@Validated
@ConfigurationProperties(prefix = "agent.models")
public record AgentModelProperties(
        @DefaultValue({"gemma4:e2b", "gemma4:e4b"}) @NotNull
        List<@NotBlank(message = "no puede haber nombres vacíos")
             @Pattern(regexp = "^[A-Za-z0-9._:/-]+$", message = "formato de modelo inválido") String> allowed) {
}
