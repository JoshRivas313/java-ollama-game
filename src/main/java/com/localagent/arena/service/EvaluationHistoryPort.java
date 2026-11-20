package com.localagent.arena.service;

import com.localagent.arena.model.BenchmarkRecord;
import com.localagent.arena.model.RunRecord;

import java.util.List;
import java.util.Map;

/** Dónde se leen las mediciones ya guardadas. Consultar no llama al modelo. */
public interface EvaluationHistoryPort {

    /** Los agregados de todas las mediciones, de la más antigua a la más reciente. */
    List<BenchmarkRecord> allMeasurements();

    /** El detalle de cada repetición de una medición (vacío si esa medición solo guardó agregados). */
    List<RunRecord> runsOf(String batch);

    /** Las mediciones que conservan detalle, con su procedencia. */
    Map<String, String> sourcesOfBatchesWithRuns();
}
