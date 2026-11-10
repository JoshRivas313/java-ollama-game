package com.localagent.image.controller.dto;

import com.localagent.common.controller.dto.ApiFailure;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Estado de un dibujo que se crea en segundo plano: consúltalo hasta que status deje de ser RUNNING")
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ImageJobResponse(
        String id,
        @Schema(description = "RUNNING, DONE, FAILED o CANCELLED") String status,
        @Schema(description = "Milisegundos desde que empezó (hasta que terminó, si ya terminó)") long elapsedMs,
        @Schema(description = "El dibujo; solo con status DONE") ImageResponse image,
        @Schema(description = "La causa; solo con status FAILED") ApiFailure error) {
}
