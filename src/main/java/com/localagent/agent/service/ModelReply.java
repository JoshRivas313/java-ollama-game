package com.localagent.agent.service;

import com.localagent.common.service.TokenUsage;

/**
 * Respuesta cruda del modelo: el texto tal como lo escribió, sin reescribir.
 *
 * @param text     respuesta del modelo (vacía si no devolvió texto)
 * @param thinking razonamiento del modelo (null si thinking mode está apagado)
 * @param model    modelo que realmente respondió
 * @param usage    tokens consumidos por la consulta; null si el modelo no los informó
 */
public record ModelReply(String text, String thinking, String model, TokenUsage usage, String systemPrompt) {

    public ModelReply(String text, String thinking, String model, TokenUsage usage) {
        this(text, thinking, model, usage, null);
    }

    public ModelReply(String text, String thinking, String model) {
        this(text, thinking, model, null, null);
    }
}
