package com.localagent.adapter.in.http.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

public record AgentResponse<T>(
        boolean success,
        String message,
        @Schema(description = "QUERY, ACTION u OUT_OF_SCOPE según el modelo; null si no respetó el esquema")
        String intent,
        @Schema(description = "Modelo que respondió") String model,
        @Schema(description = "Razonamiento del modelo (solo con thinking=true)") String thinking,
        List<String> toolsUsed,
        long executionTimeMs,
        @Schema(description = "Resultado real de cada tool, indexado por nombre de tool") T data,
        List<String> errors,
        @Schema(description = "Cuándo terminó cada tool, en ms desde el inicio de la consulta; el resto del tiempo es del modelo")
        List<ToolCall> toolCalls
) {

    public record ToolCall(String tool, long atMs, boolean failed) {
    }
}
