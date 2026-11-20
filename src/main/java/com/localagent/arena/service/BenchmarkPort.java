package com.localagent.arena.service;

import java.util.List;
import com.localagent.arena.model.BenchmarkRecord;

/** Dónde se guardan y se leen las mediciones de los modelos. */
public interface BenchmarkPort {

    /** Las filas de la medición más reciente (vacío si nunca se midió). */
    List<BenchmarkRecord> latestBatch();
}
