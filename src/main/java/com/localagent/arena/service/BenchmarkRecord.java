package com.localagent.arena.service;

import java.time.LocalDateTime;

/** Lo que midió una evaluación de un modelo en un caso: cuántas veces eligió bien y cuánto tardó de media. */
public record BenchmarkRecord(String batch, LocalDateTime measuredAt, String model, String caseName, int runs, int correct, long avgMs) {
}
