package com.localagent.arena.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "La jugada de la persona")
public record PlayerMoveRequest(
        @Schema(description = "golpe, rayo, escudo o curar", example = "rayo")
        @NotBlank(message = "move es obligatorio") @Size(max = 16, message = "move admite como máximo 16 caracteres") String move) {
}
