package com.localagent.arena.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "El objeto de la mochila que usa la persona")
public record PlayerItemRequest(
        @Schema(description = "botiquin o batido", example = "botiquin")
        @NotBlank(message = "item es obligatorio") @Size(max = 16, message = "item admite como máximo 16 caracteres") String item) {
}
