package com.localagent.application.dto;

/**
 * Un avance real de una consulta, para mostrarlo mientras ocurre en lugar de esperar al final.
 *
 * @param phase  MODEL (el modelo empezó a trabajar) o TOOL (una herramienta terminó)
 * @param detail nombre de la herramienta cuando phase es TOOL; null en los demás casos
 * @param failed true si la herramienta falló
 * @param atMs   milisegundos desde que empezó la consulta
 */
public record Progress(String phase, String detail, boolean failed, long atMs) {
}
