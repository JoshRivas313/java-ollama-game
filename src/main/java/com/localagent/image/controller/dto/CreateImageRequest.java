package com.localagent.image.controller.dto;

import com.localagent.image.service.impl.CreateImageUseCaseImpl;

import com.localagent.agent.controller.dto.AgentQueryRequest;

import com.localagent.image.service.ImageStyle;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** La descripción es una entrada del usuario que acaba en un prompt: se acota para que no sea un canal de abuso. */
public record CreateImageRequest(
        @Schema(description = "Qué dibujar; el modelo hace un dibujo vectorial sencillo, no una foto", example = "Un paisaje de montañas andinas con un sol al atardecer")
        @NotBlank(message = "prompt es obligatorio")
        @Size(max = CreateImageUseCaseImpl.MAX_DESCRIPTION, message = "prompt admite como máximo 300 caracteres") String prompt,

        @Schema(description = "Modelo a usar; si se omite, el configurado", example = "gemma4:e2b", nullable = true)
        @Size(max = 64, message = "el nombre del modelo es demasiado largo")
        @Pattern(regexp = AgentQueryRequest.MODEL_PATTERN, message = "el nombre del modelo tiene un formato inválido") String model,
        @Schema(description = "Estilo: ILLUSTRATION, ICON o DIAGRAM; por defecto ILLUSTRATION")
        ImageStyle style) {

    public CreateImageRequest(String prompt, String model) { this(prompt, model, null); }
}
