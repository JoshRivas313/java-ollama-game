package com.localagent.agent.model;

import com.localagent.common.model.TokenUsage;

/**
 * Resultado de clasificar una petición: la intención (null si no se pudo) y los tokens que costó esa llamada al modelo
 * (null si el modelo no los informó o no hubo llamada).
 */
public record Classification(AgentIntent intent, TokenUsage usage) {
}
