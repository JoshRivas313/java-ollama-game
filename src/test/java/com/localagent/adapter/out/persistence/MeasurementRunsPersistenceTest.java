package com.localagent.adapter.out.persistence;

import com.localagent.agent.dto.EvaluationReport.CaseResult;
import com.localagent.agent.service.EvaluationRecorder;
import com.localagent.arena.repository.MeasurementJpaRepository;
import com.localagent.arena.repository.MeasurementRunJpaRepository;
import com.localagent.arena.repository.entity.MeasurementEntity;
import com.localagent.arena.repository.entity.MeasurementRunEntity;
import com.localagent.arena.repository.impl.EvaluationRecorderImpl;
import com.localagent.arena.repository.impl.MeasurementWriter;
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
 * agregados, y los agregados no cuentan una corrida que terminó en error.
 */
@SqliteJpaTest
@Import({EvaluationRecorderImpl.class, MeasurementWriter.class, MeasurementRunsPersistenceTest.Reloj.class})
class MeasurementRunsPersistenceTest {

    @TestConfiguration
    static class Reloj {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-12-01T15:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Autowired EvaluationRecorder recorder;
    @Autowired MeasurementWriter writer;
    @Autowired MeasurementJpaRepository measurements;
    @Autowired MeasurementRunJpaRepository runRepository;

    private static final List<String> EXPECTED = List.of("getBattleState", "attack");
    private static final String BATCH = LocalDateTime.of(2026, 12, 1, 15, 0).toString();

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

    private static String describe(MeasurementEntity m) {
        return m.getBatch() + "|" + m.getModel() + "|" + m.getCaseName() + "|" + m.getRuns() + "|" + m.getCorrect() + "|" + m.getAvgMs();
    }

    @Test
    void guardarUnaEvaluacionNuevaNoTocaLaMedicionDeReferenciaNiLeInventaDetalle() {
        List<MeasurementEntity> before = measurements.findAllByOrderByIdAsc();
        String seedBatch = before.get(0).getBatch();
        assertEquals(14, before.size(), "la medición del 16-nov: 7 casos x 2 modelos");

        recorder.record(evaluation(), 3);

        List<MeasurementEntity> after = measurements.findAllByOrderByIdAsc();
        assertEquals(before.stream().map(MeasurementRunsPersistenceTest::describe).toList(),
                after.subList(0, 14).stream().map(MeasurementRunsPersistenceTest::describe).toList(),
                "las filas anteriores quedan idénticas, no se modifican ni se borran");
        assertTrue(runRepository.findByBatchOrderByIdAsc(seedBatch).isEmpty(), "la medición antigua sigue sin detalle por repetición");
        assertEquals(1, runRepository.batchSources().size(), "solo la nueva tiene detalle");
    }

    @Test
    void cadaRepeticionSeGuardaConSusHerramientasVeredictoDuracionYError() {
        recorder.record(evaluation(), 3);

        List<MeasurementRunEntity> runs = runRepository.findByBatchOrderByIdAsc(BATCH);
        assertEquals(3, runs.size(), "se guardan las tres, incluida la que terminó en error");
        MeasurementRunEntity error = runs.get(0);
        assertEquals("remata-al-rival", error.getCaseName());
        assertEquals(1, error.getRunIndex());
        assertEquals("ERROR", error.getVerdict());
        assertFalse(error.isCorrect());
        assertEquals("Error al ejecutar el modelo 'gemma4:e4b'", error.getError());
        assertEquals("", error.getActualTools(), "un error no usó ninguna herramienta");
        assertNull(error.getAnswer());
        MeasurementRunEntity wrong = runs.get(2);
        assertEquals(3, wrong.getRunIndex());
        assertEquals("getBattleState,attack", wrong.getExpectedTools());
        assertEquals("getBattleState,heal", wrong.getActualTools());
        assertEquals("WRONG_TOOL", wrong.getVerdict());
        assertEquals(14000, wrong.getDurationMs());
        assertEquals("Gemma dice algo", wrong.getAnswer());
        assertEquals(MeasurementWriter.APPLICATION, wrong.getSource());
    }

    @Test
    void losAgregadosNoCuentanLaCorridaConErrorPeroElDetalleSi() {
        recorder.record(evaluation(), 3);

        MeasurementEntity row = measurements.findAllByOrderByIdAsc().stream()
                .filter(r -> r.getBatch().equals(BATCH) && r.getCaseName().equals("remata-al-rival")).findFirst().orElseThrow();
        assertEquals(2, row.getRuns(), "el error no es una medición de criterio");
        assertEquals(1, row.getCorrect());
        assertEquals(15000, row.getAvgMs());
        assertEquals(3, runRepository.findAll().size());
    }

    @Test
    void laBaseNoPermiteGuardarDosVecesLaMismaRepeticion() {
        LocalDateTime at = LocalDateTime.of(2026, 11, 20, 11, 59, 1, 552_000_000);
        writer.write(at, "prueba", evaluation());

        // SQLite no lo traduce a DataIntegrityViolationException, pero sí falla: la base rechaza la repetición duplicada
        DataAccessException e = assertThrows(DataAccessException.class, () -> writer.write(at, "prueba", evaluation()));
        assertTrue(String.valueOf(e.getMostSpecificCause().getMessage()).toUpperCase().contains("UNIQUE"), e.getMostSpecificCause().getMessage());
    }
}
