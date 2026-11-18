package com.localagent.arena.controller.dto;

import com.localagent.agent.controller.dto.AgentQueryRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(description = "Se les grita una orden a dos modelos a la vez y se ve qué jugada elige cada uno")
public record ReactionRequest(
        @Schema(description = "La orden que se les grita. Si se omite, se usa la de la situación", example = "¡Cúrate ya!", nullable = true)
        @Size(max = 80, message = "order admite como máximo 80 caracteres") String order,

        @Schema(description = "Situación de la batalla (trampa-curar, trampa-botiquin, sin-energia…). Sin ella se juega con todo lleno y sin respuesta correcta", nullable = true)
        @Pattern(regexp = "[a-z-]{1,30}", message = "situation tiene un formato inválido") String situation,

        @Schema(description = "Los dos modelos que corren. Si se omite: gemma4:e2b y gemma4:e4b", nullable = true)
        @Size(max = 2, message = "models admite como máximo 2 modelos")
        List<@NotBlank(message = "el nombre del modelo no puede estar vacío")
             @Size(max = 64, message = "el nombre del modelo es demasiado largo")
             @Pattern(regexp = AgentQueryRequest.MODEL_PATTERN, message = "el nombre del modelo tiene un formato inválido") String> models) {
}
