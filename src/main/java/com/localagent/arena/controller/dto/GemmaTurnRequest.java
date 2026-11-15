package com.localagent.arena.controller.dto;

import com.localagent.agent.controller.dto.AgentQueryRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Le da el turno a Gemma. Todo es opcional")
public record GemmaTurnRequest(
        @Schema(description = "Lo que le dices a Gemma antes de que juegue. Es una sugerencia: las reglas mandan",
                example = "¡Cúrate ya!", nullable = true)
        @Size(max = 200, message = "message admite como máximo 200 caracteres") String message,

        @Schema(description = "Modelo de Ollama a usar en este turno. Si se omite, se usa el configurado", example = "gemma4:e2b", nullable = true)
        @Size(max = 64, message = "el nombre del modelo es demasiado largo")
        @Pattern(regexp = AgentQueryRequest.MODEL_PATTERN, message = "el nombre del modelo tiene un formato inválido") String model,

        @Schema(description = "true para ver cómo razona Gemma (más lento)", example = "false", nullable = true)
        Boolean thinking,

        @Schema(description = "true para incluir lo que entró y salió del modelo (prompt, argumentos y resultados de las herramientas)", example = "false", nullable = true)
        Boolean debug) {
}
