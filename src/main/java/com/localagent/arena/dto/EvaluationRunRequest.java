package com.localagent.arena.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@Schema(description = "Medir ahora: corre la evaluación de siempre (los casos por defecto) con los dos modelos y la guarda con la fecha de hoy")
public record EvaluationRunRequest(
        @Schema(description = "Cuántas veces se repite cada escenario (1 a 5). Si se omite, 1", example = "1", nullable = true)
        @Min(value = 1, message = "runs debe ser al menos 1")
        @Max(value = 5, message = "runs admite como máximo 5 repeticiones") Integer runs) {

    public int repeats() {
        return runs == null ? 1 : runs;
    }
}
