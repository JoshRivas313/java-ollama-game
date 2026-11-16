package com.localagent.arena.service;

import java.util.List;

/**
 * La última medición de los modelos, lista para mostrar: por modelo, cuántos casos acertó y cuánto tardó, y el detalle por caso.
 *
 * @param measuredAt     cuándo se midió (ISO-8601, hora local del servidor)
 * @param runsPerCase    repeticiones por caso
 */
public record BenchmarkReport(String measuredAt, int runsPerCase, List<ModelBenchmark> models) {

    /** @param correct aciertos sumados de todos los casos; @param runs corridas sumadas; @param avgMs tiempo medio por corrida */
    public record ModelBenchmark(String model, int correct, int runs, long avgMs, List<CaseBenchmark> cases) {
    }

    public record CaseBenchmark(String name, int runs, int correct, long avgMs) {
    }
}
