package com.localagent.arena.service;

import java.util.Optional;
import com.localagent.arena.dto.BenchmarkReport;

public interface BenchmarkUseCase {

    /** La última medición guardada, o vacío si todavía no hay ninguna. */
    Optional<BenchmarkReport> latest();
}
