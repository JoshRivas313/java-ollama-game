package com.localagent.application.dto;

/**
 * Respuesta del modelo.
 *
 * @param answer     respuesta ya tipada; si el modelo no respetó el esquema, {@code intent} es null y
 *                   {@code summary} contiene el texto crudo
 * @param thinking   razonamiento del modelo (null si thinking mode está apagado)
 * @param model      modelo que realmente respondió
 * @param structured true si la salida se pudo convertir al objeto tipado
 */
public record ModelReply(AgentAnswer answer, String thinking, String model, boolean structured) {
}
