package com.localagent.adapter.in.http.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Consulta en lenguaje natural para el agente local")
public record AgentQueryRequest(
        @Schema(description = "Lo que quieres preguntar o pedirle al agente",
                example = "¿Qué productos tienen stock crítico?")
        @NotBlank(message = "message es obligatorio") @Size(max = 2000, message = "message admite como máximo 2000 caracteres") String message,

        @Schema(description = "Modelo de Ollama a usar en esta consulta. Si se omite, se usa el configurado.",
                example = "gemma4:e4b", nullable = true)
        @Size(max = 64, message = "el nombre del modelo es demasiado largo")
        @Pattern(regexp = MODEL_PATTERN, message = "el nombre del modelo tiene un formato inválido")
        String model,

        @Schema(description = "true para activar thinking mode y ver el razonamiento del modelo (más lento)",
                example = "false", nullable = true)
        Boolean thinking) {

    /** Nombre de modelo de Ollama: letras, dígitos y . _ : / - (por ejemplo gemma4:e4b). */
    public static final String MODEL_PATTERN = "^[A-Za-z0-9._:/-]*$";
}
