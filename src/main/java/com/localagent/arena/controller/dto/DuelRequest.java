package com.localagent.arena.controller.dto;

import com.localagent.agent.controller.dto.AgentQueryRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(description = "Pone a los modelos en la misma situación, varias rondas, uno tras otro")
public record DuelRequest(
        @Schema(description = "normal, trampa-curar, trampa-botiquin o sin-energia", example = "trampa-curar")
        @NotBlank(message = "situation es obligatoria") String situation,

        @Schema(description = "Modelos que se enfrentan (de 1 a 3). Si se omite: gemma4:e2b y gemma4:e4b", nullable = true)
        @Size(max = 3, message = "models admite como máximo 3 modelos")
        List<@NotBlank(message = "el nombre del modelo no puede estar vacío")
             @Size(max = 64, message = "el nombre del modelo es demasiado largo")
             @Pattern(regexp = AgentQueryRequest.MODEL_PATTERN, message = "el nombre del modelo tiene un formato inválido") String> models,

        @Schema(description = "Rondas por modelo, de 1 a 5 (por defecto 3)", example = "3", nullable = true)
        @Min(value = 1, message = "rounds debe ser al menos 1") @Max(value = 5, message = "rounds admite como máximo 5")
        Integer rounds) {
}
