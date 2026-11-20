package com.localagent.arena.dto;

/** Lo que quedó guardado al importar una evaluación ya hecha. */
public record EvaluationImportResult(String batch, int runs, int errorRuns, int aggregateRows, String source) {
}
