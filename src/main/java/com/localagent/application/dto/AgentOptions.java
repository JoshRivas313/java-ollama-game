package com.localagent.application.dto;

/**
 * Opciones por consulta.
 *
 * @param model    modelo a usar; null = el configurado por defecto
 * @param thinking true para activar thinking mode y devolver el razonamiento del modelo
 */
public record AgentOptions(String model, boolean thinking) {

    public static AgentOptions defaults() {
        return new AgentOptions(null, false);
    }
}
