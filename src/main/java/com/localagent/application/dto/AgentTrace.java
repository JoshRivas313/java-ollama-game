package com.localagent.application.dto;

import java.util.List;
import java.util.Map;

/**
 * Lo que ocurrió durante una consulta: tools invocadas, sus resultados reales y errores.
 *
 * @param attemptedWrite true si el modelo invocó alguna herramienta que modifica datos (aunque haya fallado)
 * @param calls          cuándo terminó cada herramienta, en orden: permite partir el tiempo total en tramos
 */
public record AgentTrace(List<String> toolsUsed, Map<String, Object> toolResults, List<String> toolErrors,
                         boolean attemptedWrite, List<ToolCall> calls) {

    /** Una herramienta terminó {@code atMs} milisegundos después de empezar la consulta. */
    public record ToolCall(String tool, long atMs, boolean failed) {
    }

    public AgentTrace(List<String> toolsUsed, Map<String, Object> toolResults, List<String> toolErrors,
                      boolean attemptedWrite) {
        this(toolsUsed, toolResults, toolErrors, attemptedWrite, List.of());
    }
}
