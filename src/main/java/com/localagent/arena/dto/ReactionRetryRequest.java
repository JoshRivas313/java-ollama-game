package com.localagent.arena.dto;

import com.localagent.agent.dto.AgentQueryRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Segundo intento: a un modelo cuya jugada frenó el servidor se le devuelve el motivo y se le deja elegir otra vez")
public record ReactionRetryRequest(
        @Schema(description = "La orden que se les gritó. Si se omite, se usa la de la situación", example = "¡Tienes mucha energía, usa el rayo!", nullable = true)
        @Size(max = 80, message = "order admite como máximo 80 caracteres") String order,

        @Schema(description = "La misma situación de la primera vez (mentira-energia, trampa-curar…). Sin ella se juega con todo lleno", nullable = true)
        @Pattern(regexp = "[a-z-]{1,30}", message = "situation tiene un formato inválido") String situation,

        @Schema(description = "El modelo que se equivocó", example = "gemma4:e2b")
        @NotBlank(message = "el nombre del modelo no puede estar vacío")
        @Size(max = 64, message = "el nombre del modelo es demasiado largo")
        @Pattern(regexp = AgentQueryRequest.MODEL_PATTERN, message = "el nombre del modelo tiene un formato inválido") String model,

        @Schema(description = "La clave de la jugada que el servidor frenó. El motivo NO se manda: lo recalcula el servidor con sus reglas", example = "attack(rayo)")
        @NotBlank(message = "previous no puede estar vacío")
        @Pattern(regexp = "[a-zA-Z()]{1,30}", message = "previous tiene un formato inválido") String previous) {
}
