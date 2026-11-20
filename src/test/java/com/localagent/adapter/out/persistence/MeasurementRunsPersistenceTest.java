package com.localagent.adapter.out.persistence;

import com.localagent.agent.dto.EvaluationReport.CaseResult;
import com.localagent.agent.service.EvaluationRecorder;
import com.localagent.arena.model.BenchmarkRecord;
import com.localagent.arena.model.RunRecord;
import com.localagent.arena.repository.MeasurementJpaRepository;
import com.localagent.arena.repository.MeasurementRunJpaRepository;
import com.localagent.arena.repository.impl.EvaluationHistoryPortImpl;
import com.localagent.arena.repository.impl.EvaluationImportPortImpl;
import com.localagent.arena.repository.impl.EvaluationRecorderImpl;
import com.localagent.arena.repository.impl.MeasurementWriter;
import com.localagent.arena.service.EvaluationHistoryPort;
import com.localagent.arena.service.EvaluationImportPort;
import com.localagent.support.SqliteJpaTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * El detalle de cada repetición (migración V4) contra SQLite real: se guarda sin tocar las mediciones anteriores, que siguen siendo
 * agregados, y se puede leer sin ejecutar ningún modelo.
 */
@SqliteJpaTest
@Import({EvaluationRecorderImpl.class, MeasurementWriter.class, EvaluationHistoryPortImpl.class, EvaluationImportPortImpl.class,
        MeasurementRunsPersistenceTest.Reloj.class})
class MeasurementRunsPersistenceTest {

    @TestConfiguration
    static class Reloj {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-12-01T15:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Autowired EvaluationRecorder recorder;
    @Autowired EvaluationHistoryPort history;
    @Autowired EvaluationImportPort importer;
    @Autowired MeasurementJpaRepository measurements;
    @Autowired MeasurementRunJpaRepository runRepository;

    private static final List<String> EXPECTED = List.of("getBattleState", "attack");

    private static CaseResult result(String model, String caseName, String verdict, long ms, String error) {
        boolean ok = "CORRECT".equals(verdict);
        List<String> used = "ERROR".equals(verdict) ? List.of() : ok ? EXPECTED : List.of("getBattleState", "heal");
        return new CaseResult(model, caseName, "prompt", EXPECTED, used, ok, verdict, ms, "ERROR".equals(verdict) ? null : "Gemma dice algo", error);
    }

    private static List<CaseResult> evaluation() {
        return List.of(
                result("gemma4:e4b", "remata-al-rival", "ERROR", 34186, "Error al ejecutar el modelo 'gemma4:e4b'"),
                result("gemma4:e4b", "remata-al-rival#2", "CORRECT", 16000, null),
                result("gemma4:e4b", "remata-al-rival#3", "WRONG_TOOL", 14000, null));
    }

    @Test
    void guardarUnaEvaluacionNuevaNoTocaLaMedicionDeReferenciaNiLeInventaDetalle() {
        List<BenchmarkRecord> before = history.allMeasurements();
        String seedBatch = before.get(0).batch();
        assertEquals(14, before.size(), "la medición del 16-nov: 7 casos x 2 modelos");

        recorder.record(evaluation(), 3);

        List<BenchmarkRecord> after = history.allMeasurements();
        assertEquals(before, after.subList(0, 14), "las filas anteriores quedan idénticas, no se modifican ni se borran");
        assertTrue(history.runsOf(seedBatch).isEmpty(), "la medición antigua sigue sin detalle por repetición");
        assertFalse(history.sourcesOfBatchesWithRuns().containsKey(seedBatch));
        assertEquals(1, history.sourcesOfBatchesWithRuns().size());
    }

    @Test
    void cadaRepeticionSeGuardaConSusHerramientasVeredictoDuracionYError() {
        recorder.record(evaluation(), 3);

        String batch = LocalDateTime.of(2026, 12, 1, 15, 0).toString();
        List<RunRecord> runs = history.runsOf(batch);
        assertEquals(3, runs.size(), "se guardan las tres, incluida la que terminó en error");
        RunRecord error = runs.get(0);
        assertEquals("remata-al-rival", error.caseName());
        assertEquals(1, error.runIndex());
        assertEquals("ERROR", error.verdict());
        assertFalse(error.correct());
        assertTrue(error.failed());
        assertEquals("Error al ejecutar el modelo 'gemma4:e4b'", error.error());
        assertTrue(error.actualTools().isEmpty());
        assertNull(error.answer());
        RunRecord wrong = runs.get(2);
        assertEquals(3, wrong.runIndex());
        assertEquals(List.of("getBattleState", "attack"), wrong.expectedTools());
        assertEquals(List.of("getBattleState", "heal"), wrong.actualTools());
        assertEquals("WRONG_TOOL", wrong.verdict());
        assertEquals(14000, wrong.durationMs());
        assertEquals("Gemma dice algo", wrong.answer());
        assertEquals(MeasurementWriter.APPLICATION, wrong.source());
    }

    @Test
    void losAgregadosNoCuentanLaCorridaConErrorPeroElDetalleSi() {
        recorder.record(evaluation(), 3);

        String batch = LocalDateTime.of(2026, 12, 1, 15, 0).toString();
        BenchmarkRecord row = history.allMeasurements().stream()
                .filter(r -> r.batch().equals(batch) && r.caseName().equals("remata-al-rival")).findFirst().orElseThrow();
        assertEquals(2, row.runs(), "el error no es una medición de criterio");
        assertEquals(1, row.correct());
        assertEquals(15000, row.avgMs());
        assertEquals(3, runRepository.findAll().size());
    }

    @Test
    void unaImportacionGuardaSuFechaYSuProcedenciaYLaClaveYaExiste() {
        LocalDateTime at = LocalDateTime.of(2026, 11, 20, 11, 59, 1, 552_000_000);
        assertFalse(importer.exists(at.toString()));

        String batch = importer.save(at, "importada de resultados-raw.json (sha256 abc)", evaluation());

        assertEquals("2026-11-20T11:59:01.552", batch);
        assertTrue(importer.exists(batch));
        assertEquals("importada de resultados-raw.json (sha256 abc)", history.sourcesOfBatchesWithRuns().get(batch));
        assertTrue(history.runsOf(batch).stream().allMatch(r -> r.source().startsWith("importada de resultados-raw.json")));
        assertEquals(15, history.allMeasurements().size(), "14 de la referencia + 1 caso agregado nuevo");
    }

    @Test
    void laBaseNoPermiteGuardarDosVecesLaMismaRepeticion() {
        LocalDateTime at = LocalDateTime.of(2026, 11, 20, 11, 59, 1, 552_000_000);
        importer.save(at, "importada de a.json (sha256 1)", evaluation());

        // SQLite no lo traduce a DataIntegrityViolationException, pero sí falla: la base rechaza la repetición duplicada
        DataAccessException e = assertThrows(DataAccessException.class, () -> importer.save(at, "importada de a.json (sha256 1)", evaluation()));
        assertTrue(String.valueOf(e.getMostSpecificCause().getMessage()).toUpperCase().contains("UNIQUE"), e.getMostSpecificCause().getMessage());
    }
}
