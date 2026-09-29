package com.localagent.application.dto;

import java.util.List;
import java.util.Map;

/** Lo que ocurrió durante una consulta: tools invocadas, sus resultados reales y errores. */
public record AgentTrace(List<String> toolsUsed, Map<String, Object> toolResults, List<String> toolErrors) {
}
