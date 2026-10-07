package com.localagent.application.dto;

/**
 * Respuesta cruda del modelo: el texto tal como lo escribió, sin reescribir.
 *
 * @param text     respuesta del modelo (vacía si no devolvió texto)
 * @param thinking razonamiento del modelo (null si thinking mode está apagado)
 * @param model    modelo que realmente respondió
 */
public record ModelReply(String text, String thinking, String model) {
}
