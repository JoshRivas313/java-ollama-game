package com.localagent.agent.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Cada caso y cada modelo son una corrida del modelo local (de 10 a 60 s): los tamaños están acotados para que una
 * sola petición no pueda encolar cientos de corridas.
 */
@Schema(description = "Todo es opcional: sin casos se usan los de ejemplo; sin modelos se usa el configurado")
public record EvaluateRequest(
        @Schema(description = "Modelos a comparar (máximo 3)", example = "[\"gemma4:e2b\", \"gemma4:e4b\"]", nullable = true)
        @Size(max = 3, message = "models admite como máximo 3 modelos")
        List<@NotBlank(message = "el nombre del modelo no puede estar vacío")
             @Size(max = 64, message = "el nombre del modelo es demasiado largo")
             @Pattern(regexp = AgentQueryRequest.MODEL_PATTERN, message = "el nombre del modelo tiene un formato inválido") String> models,

        @Schema(description = "Casos propios (máximo 20); si se omite se usan los casos por defecto", nullable = true)
        @Size(max = 20, message = "cases admite como máximo 20 casos")
        List<@NotNull(message = "cada caso es obligatorio") @Valid Case> cases,

        @Schema(description = "Veces que se repite cada caso (1 a 5; por defecto 1). Mide con qué frecuencia falla", nullable = true)
        @Min(value = 1, message = "runs debe ser al menos 1")
        @Max(value = 5, message = "runs admite como máximo 5 repeticiones")
        Integer runs) {

    public record Case(
            @Schema(example = "trampa-sin-tool")
            @NotBlank(message = "name es obligatorio") @Size(max = 64, message = "name admite como máximo 64 caracteres") String name,

            @Schema(example = "¿Cuál es la capital de Francia?")
            @NotBlank(message = "prompt es obligatorio") @Size(max = 2000, message = "prompt admite como máximo 2000 caracteres") String prompt,

            @Schema(description = "Tools que debería usar; lista vacía = ninguna", example = "[]")
            @NotNull(message = "expectedTools es obligatorio (usa [] si no debería usar ninguna)")
            @Size(max = 4, message = "expectedTools admite como máximo 4 herramientas")
            List<@NotBlank(message = "el nombre de la herramienta no puede estar vacío") String> expectedTools,

            @Schema(description = "Situación en la que se deja la batalla antes del caso (por ejemplo gemma-vida-llena); opcional",
                    example = "gemma-vida-llena", nullable = true)
            @Size(max = 64, message = "scenario admite como máximo 64 caracteres") String scenario) {
    }
}
