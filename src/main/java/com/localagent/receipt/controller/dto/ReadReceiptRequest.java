package com.localagent.receipt.controller.dto;

import com.localagent.agent.controller.dto.AgentQueryRequest;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** El texto de una boleta es una entrada del usuario que acaba en un prompt: se acota para que no sea un canal de abuso. */
public record ReadReceiptRequest(
        @Schema(description = "Texto de la boleta o factura, tal como se copió", example = "2 Teclado Logitech 180.00 360.00\nTOTAL 360.00")
        @NotBlank(message = "text es obligatorio") @Size(max = 4000, message = "text admite como máximo 4000 caracteres") String text,

        @Schema(description = "Modelo a usar; si se omite, el configurado", example = "gemma4:e2b", nullable = true)
        @Size(max = 64, message = "el nombre del modelo es demasiado largo")
        @Pattern(regexp = AgentQueryRequest.MODEL_PATTERN, message = "el nombre del modelo tiene un formato inválido") String model) {
}
