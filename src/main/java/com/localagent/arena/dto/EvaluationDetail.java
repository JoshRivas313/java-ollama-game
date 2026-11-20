package com.localagent.arena.dto;

import java.util.List;

/**
 * Una medición guardada con todo el detalle disponible: por modelo, por escenario y, si se conservó, por repetición. Sin detalle
 * ({@code hasDetail} falso) cada escenario trae solo cuántas veces acertó y el tiempo medio, y {@code repetitions} va vacío.
 */
public record EvaluationDetail(String batch, String measuredAt, boolean hasDetail, String source, List<ModelDetail> models) {

    public record ModelDetail(String model, int correct, int runs, int errors, long avgMs, List<CaseDetail> cases) {
    }

    /** @param expectedTools lo que debía usar (vacío si la medición no lo guardó o si no debía usar ninguna) */
    public record CaseDetail(String name, List<String> expectedTools, int runs, int correct, long avgMs, List<RunDetail> repetitions) {
    }

    public record RunDetail(int index, List<String> expectedTools, List<String> actualTools, String verdict, boolean correct,
                            long durationMs, String error) {
    }
}
