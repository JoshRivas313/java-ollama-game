package com.localagent.adapter.in.http.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Consulta en lenguaje natural para el agente local")
public record AgentQueryRequest(
        @Schema(description = "Lo que quieres preguntar o pedirle al agente",
                example = "¿Qué productos tienen stock crítico?")
        @NotBlank(message = "message es obligatorio") @Size(max = 2000) String message,

        @Schema(description = "Modelo de Ollama a usar en esta consulta. Si se omite, se usa el configurado.",
                example = "gemma4:e4b", nullable = true)
        String model,

        @Schema(description = "true para activar thinking mode y ver el razonamiento del modelo (más lento)",
                example = "false", nullable = true)
        Boolean thinking) {
}
