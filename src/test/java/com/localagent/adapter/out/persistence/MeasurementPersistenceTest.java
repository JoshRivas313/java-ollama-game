package com.localagent.adapter.out.persistence;

import com.localagent.agent.service.EvaluationRecorder;
import com.localagent.agent.dto.EvaluationReport.CaseResult;
import com.localagent.arena.repository.impl.BenchmarkPortImpl;
import com.localagent.arena.repository.impl.EvaluationRecorderImpl;
import com.localagent.arena.repository.impl.MeasurementWriter;
import com.localagent.arena.service.BenchmarkPort;
import com.localagent.arena.model.BenchmarkRecord;
import com.localagent.support.SqliteJpaTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Las mediciones se guardan por modelo y caso (las repeticiones se agrupan) y se lee siempre la más reciente; la base ya trae una de referencia. */
@SqliteJpaTest
@Import({EvaluationRecorderImpl.class, MeasurementWriter.class, BenchmarkPortImpl.class, MeasurementPersistenceTest.Reloj.class})
class MeasurementPersistenceTest {

    @TestConfiguration
    static class Reloj {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-12-01T15:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Autowired EvaluationRecorder recorder;
    @Autowired BenchmarkPort reader;

    private static CaseResult result(String model, String caseName, boolean correct, long ms, String verdict) {
        return new CaseResult(model, caseName, "p", List.of("a"), List.of("a"), correct, verdict, ms, "ok", null);
    }

    @Test
    void laBaseVieneConLaMedicionDeReferenciaDeLosDosModelos() {
        List<BenchmarkRecord> rows = reader.latestBatch();
        assertEquals(14, rows.size(), "7 casos × 2 modelos");
        assertEquals(List.of("gemma4:e2b", "gemma4:e4b"), rows.stream().map(BenchmarkRecord::model).distinct().toList());
        assertTrue(rows.stream().allMatch(r -> r.runs() == 5));
    }

    @Test
    void agrupaLasRepeticionesYGuardaAciertosYTiempoMedio() {
        recorder.record(List.of(
                result("m1", "caso", true, 1000, "CORRECT"), result("m1", "caso#2", false, 3000, "WRONG_TOOL"),
                result("m1", "caso#3", true, 2000, "CORRECT"), result("m2", "caso", true, 500, "CORRECT")), 3);

        List<BenchmarkRecord> rows = reader.latestBatch();

        assertEquals(2, rows.size());
        BenchmarkRecord m1 = rows.get(0);
        assertEquals("m1", m1.model());
        assertEquals("caso", m1.caseName());
        assertEquals(3, m1.runs());
        assertEquals(2, m1.correct());
        assertEquals(2000, m1.avgMs());
        assertEquals(1, rows.get(1).runs());
    }

    @Test
    void unErrorDelModeloNoCuentaComoMedicion() {
        recorder.record(List.of(result("m1", "caso", false, 10, "ERROR"), result("m1", "caso#2", true, 20, "CORRECT")), 2);
        assertEquals(1, reader.latestBatch().get(0).runs());
    }
}
