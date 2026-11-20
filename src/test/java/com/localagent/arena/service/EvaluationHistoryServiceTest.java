package com.localagent.arena.service;

import com.localagent.arena.dto.EvaluationBatch;
import com.localagent.arena.dto.EvaluationDetail;
import com.localagent.arena.model.BenchmarkRecord;
import com.localagent.arena.model.RunRecord;
import com.localagent.arena.service.impl.EvaluationHistoryServiceImpl;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lo que se enseña de las evaluaciones guardadas: totales, detalle por repetición y mediciones antiguas que solo tienen agregados. */
class EvaluationHistoryServiceTest {

    private static final String OLD = "2026-11-16T18:14:59.450156600";
    private static final String NEW = "2026-11-20T11:59:01.552";
    private static final String SOURCE = "importada de resultados-raw.json (sha256 abc)";

    private final List<BenchmarkRecord> measurements = new ArrayList<>();
    private final List<RunRecord> runs = new ArrayList<>();

    private final EvaluationHistoryPort port = new EvaluationHistoryPort() {
        @Override public List<BenchmarkRecord> allMeasurements() { return measurements; }
        @Override public List<RunRecord> runsOf(String batch) { return runs.stream().filter(r -> r.batch().equals(batch)).toList(); }
        @Override public Map<String, String> sourcesOfBatchesWithRuns() {
            Map<String, String> out = new LinkedHashMap<>();
            runs.forEach(r -> out.putIfAbsent(r.batch(), r.source()));
            return out;
        }
    };
    private final EvaluationHistoryService service = new EvaluationHistoryServiceImpl(port);

    private void aggregate(String batch, String at, String model, String caseName, int n, int correct, long avgMs) {
        measurements.add(new BenchmarkRecord(batch, LocalDateTime.parse(at), model, caseName, n, correct, avgMs));
    }

    private void run(String model, String caseName, int index, String verdict, long ms, String error, String... used) {
        runs.add(new RunRecord(NEW, model, caseName, index, List.of("getBattleState", "attack"), List.of(used), verdict, "CORRECT".equals(verdict), ms, error, "respuesta", SOURCE));
    }

    @Test
    void unaMedicionAntiguaSoloConAgregadosSeMuestraYDiceQueNoHayDetalle() {
        aggregate(OLD, "2026-11-16T18:14:59.450", "gemma4:e2b", "vida-llena-ataca", 5, 5, 7904);
        aggregate(OLD, "2026-11-16T18:14:59.450", "gemma4:e2b", "vida-baja-cura", 5, 0, 5841);
        aggregate(OLD, "2026-11-16T18:14:59.450", "gemma4:e4b", "vida-llena-ataca", 5, 5, 21691);

        EvaluationBatch batch = service.list().get(0);
        assertEquals(OLD, batch.batch());
        assertFalse(batch.hasDetail());
        assertNull(batch.source());
        EvaluationBatch.ModelTotals e2b = batch.models().get(0);
        assertEquals("gemma4:e2b", e2b.model());
        assertEquals(5, e2b.correct());
        assertEquals(10, e2b.runs());
        assertEquals(0, e2b.errors());
        assertEquals((7904L * 5 + 5841L * 5) / 10, e2b.avgMs(), "el tiempo medio pondera por corridas de cada caso");

        EvaluationDetail detail = service.detail(OLD).orElseThrow();
        assertFalse(detail.hasDetail());
        EvaluationDetail.CaseDetail c = detail.models().get(0).cases().get(0);
        assertEquals("vida-llena-ataca", c.name());
        assertEquals(5, c.correct());
        assertTrue(c.repetitions().isEmpty(), "sin detalle no se inventan repeticiones");
        assertTrue(c.expectedTools().isEmpty(), "la medición antigua no guardó las herramientas esperadas");
    }

    @Test
    void conDetalleLosTotalesSalenDeLasRepeticionesYUnErrorNoEsAcierto() {
        aggregate(NEW, "2026-11-20T11:59:01.552", "gemma4:e4b", "remata-al-rival", 2, 2, 15000);   // la aplicación no incluye el error aquí
        run("gemma4:e4b", "remata-al-rival", 1, "ERROR", 34186, "Error al ejecutar el modelo 'gemma4:e4b'");
        run("gemma4:e4b", "remata-al-rival", 2, "CORRECT", 16000, null, "getBattleState", "attack");
        run("gemma4:e4b", "remata-al-rival", 3, "CORRECT", 14000, null, "getBattleState", "attack");

        EvaluationBatch batch = service.list().get(0);
        assertTrue(batch.hasDetail());
        assertEquals(SOURCE, batch.source());
        EvaluationBatch.ModelTotals m = batch.models().get(0);
        assertEquals(2, m.correct());
        assertEquals(3, m.runs(), "la corrida con error cuenta como corrida hecha");
        assertEquals(1, m.errors());
        assertEquals(15000, m.avgMs(), "el tiempo medio no cuenta la corrida con error");

        EvaluationDetail.CaseDetail c = service.detail(NEW).orElseThrow().models().get(0).cases().get(0);
        assertEquals(3, c.runs());
        assertEquals(2, c.correct());
        assertEquals(List.of("getBattleState", "attack"), c.expectedTools());
        assertEquals(List.of(1, 2, 3), c.repetitions().stream().map(EvaluationDetail.RunDetail::index).toList());
        EvaluationDetail.RunDetail failed = c.repetitions().get(0);
        assertEquals("ERROR", failed.verdict());
        assertFalse(failed.correct());
        assertEquals("Error al ejecutar el modelo 'gemma4:e4b'", failed.error());
        assertEquals(List.of("getBattleState", "attack"), c.repetitions().get(1).actualTools());
    }

    @Test
    void lasMedicionesVanDeLaMasRecienteALaMasAntigua() {
        aggregate(OLD, "2026-11-16T18:14:59.450", "gemma4:e2b", "vida-llena-ataca", 5, 5, 7904);
        aggregate(NEW, "2026-11-20T11:59:01.552", "gemma4:e2b", "vida-llena-ataca", 1, 1, 5900);
        run("gemma4:e2b", "vida-llena-ataca", 1, "CORRECT", 5900, null, "getBattleState", "attack");

        assertEquals(List.of(NEW, OLD), service.list().stream().map(EvaluationBatch::batch).toList());
        assertTrue(service.list().get(0).hasDetail());
        assertFalse(service.list().get(1).hasDetail());
    }

    @Test
    void unaClaveQueNoExisteNoDevuelveNadaNiInventaResultados() {
        aggregate(OLD, "2026-11-16T18:14:59.450", "gemma4:e2b", "vida-llena-ataca", 5, 5, 7904);
        assertTrue(service.detail("2030-01-01T00:00:00.000").isEmpty());
        assertTrue(new EvaluationHistoryServiceImpl(new EvaluationHistoryPort() {
            @Override public List<BenchmarkRecord> allMeasurements() { return List.of(); }
            @Override public List<RunRecord> runsOf(String batch) { return List.of(); }
            @Override public Map<String, String> sourcesOfBatchesWithRuns() { return Map.of(); }
        }).list().isEmpty());
    }
}
