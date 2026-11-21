package com.localagent.arena.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

@Schema(description = "Medir ahora: corre la evaluación de siempre (los casos por defecto) con los dos modelos y la guarda con la fecha de hoy")
public record EvaluationRunRequest(
        @Schema(description = "Cuántas veces se repite cada escenario (1 a 5). Si se omite, 1", example = "1", nullable = true)
        @Min(value = 1, message = "runs debe ser al menos 1")
        @Max(value = 5, message = "runs admite como máximo 5 repeticiones") Integer runs,

        @Schema(description = "`quick` mide solo 3 situaciones clave (≈ 90 s con los dos modelos); `full` (por defecto) mide las 7 (≈ 4 min por repetición)", example = "quick", nullable = true)
        @Pattern(regexp = "quick|full", message = "scope debe ser quick o full") String scope) {

    public int repeats() {
        return runs == null ? 1 : runs;
    }

    public boolean quick() {
        return "quick".equals(scope);
    }
}
