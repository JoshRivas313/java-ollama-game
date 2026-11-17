package com.localagent.arena.controller.dto;

import com.localagent.agent.controller.dto.AgentQueryRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(description = "Los dos modelos dibujan a la vez al personaje que se describe")
public record RaceRequest(
        @Schema(description = "Cómo es el personaje", example = "Un gato samurái con espada de fuego")
        @NotBlank(message = "prompt es obligatorio")
        @Size(max = 120, message = "prompt admite como máximo 120 caracteres") String prompt,

        @Schema(description = "Los dos modelos que corren. Si se omite: gemma4:e2b y gemma4:e4b", nullable = true)
        @Size(max = 2, message = "models admite como máximo 2 modelos")
        List<@NotBlank(message = "el nombre del modelo no puede estar vacío")
             @Size(max = 64, message = "el nombre del modelo es demasiado largo")
             @Pattern(regexp = AgentQueryRequest.MODEL_PATTERN, message = "el nombre del modelo tiene un formato inválido") String> models,

        @Schema(description = "piezas (por defecto): eligen piezas de personaje y Java las dibuja; lugar: eligen piezas de un lugar; svg: escriben el código SVG a ciegas", nullable = true,
                allowableValues = {"piezas", "lugar", "svg"})
        @Pattern(regexp = "piezas|lugar|svg", message = "mode debe ser piezas, lugar o svg") String mode) {
}
