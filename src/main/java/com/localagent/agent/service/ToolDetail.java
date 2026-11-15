package com.localagent.agent.service;

import java.util.Map;

/**
 * Una llamada a una herramienta con todo lo que se vio: qué argumentos mandó el modelo, qué le devolvió el servidor y cuándo
 * terminó. Es lo que enseña el inspector de JSON de la pantalla.
 *
 * @param result lo que recibió el modelo; si la herramienta falló, {"error": "..."}
 * @param atMs   milisegundos desde que empezó la consulta
 */
public record ToolDetail(String tool, Map<String, Object> arguments, Object result, boolean failed, long atMs) {
}
