package com.localagent.arena.service;

import com.localagent.arena.service.impl.BenchmarkServiceImpl;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.localagent.arena.dto.BenchmarkReport;
import com.localagent.arena.model.BenchmarkRecord;

class BenchmarkServiceTest {

    private static final LocalDateTime AT = LocalDateTime.of(2026, 11, 16, 10, 0);

    private static BenchmarkRecord row(String model, String name, int runs, int correct, long ms) {
        return new BenchmarkRecord("lote", AT, model, name, runs, correct, ms);
    }

    @Test
    void sinMedicionesNoHayInforme() {
        assertTrue(new BenchmarkServiceImpl(List::of).latest().isEmpty());
    }

    @Test
    void sumaAciertosYPromediaElTiempoPonderadoPorCorridasDeCadaModelo() {
        BenchmarkService uc = new BenchmarkServiceImpl(() -> List.of(
                row("pequeño", "a", 5, 5, 1000), row("grande", "a", 5, 5, 3000),
                row("pequeño", "b", 5, 0, 3000), row("grande", "b", 5, 4, 5000)));

        BenchmarkReport r = uc.latest().orElseThrow();

        assertEquals(5, r.runsPerCase());
        assertEquals(2, r.models().size());
        BenchmarkReport.ModelBenchmark small = r.models().get(0), big = r.models().get(1);
        assertEquals("pequeño", small.model());
        assertEquals(5, small.correct());
        assertEquals(10, small.runs());
        assertEquals(2000, small.avgMs(), "(5 × 1000 + 5 × 3000) / 10");
        assertEquals(9, big.correct());
        assertEquals(4000, big.avgMs());
        assertEquals(List.of("a", "b"), small.cases().stream().map(BenchmarkReport.CaseBenchmark::name).toList());
        assertEquals(AT.toString(), r.measuredAt());
    }
}
