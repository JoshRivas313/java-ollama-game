package com.localagent.arena.service;

import java.util.Optional;

public interface BenchmarkUseCase {

    /** La última medición guardada, o vacío si todavía no hay ninguna. */
    Optional<BenchmarkReport> latest();
}
