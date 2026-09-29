package com.localagent.application.dto;

/**
 * Salida estructurada que se le pide a Gemma: llega al backend como objeto tipado.
 *
 * @param summary respuesta breve para el usuario, en español
 * @param intent  QUERY si solo consultó datos, ACTION si pidió modificar algo, OUT_OF_SCOPE si no es de inventario/ventas
 */
public record AgentAnswer(String summary, AgentIntent intent) {
}
