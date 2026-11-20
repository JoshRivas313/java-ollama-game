package com.localagent.arena.service;

import com.localagent.agent.dto.EvaluationReport;
import com.localagent.agent.dto.EvaluationReport.CaseResult;
import com.localagent.agent.dto.EvaluationReport.ModelSummary;
import com.localagent.arena.dto.EvaluationImportResult;
import com.localagent.arena.model.InvalidEvaluationException;
import com.localagent.arena.service.impl.EvaluationImportServiceImpl;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Una evaluación solo se guarda si está completa y cuadra consigo misma; si no, no se guarda nada y se dice todo lo que falla. */
class EvaluationImportServiceTest {

    private static final LocalDateTime AT = LocalDateTime.parse("2026-11-20T11:59:01.552");
    private static final String SOURCE = "importada de resultados-raw.json (sha256 abc)";
    private static final List<String> EXPECTED = List.of("getBattleState", "attack");

    /** Un puerto en memoria que apunta lo que le piden guardar. */
    static class FakePort implements EvaluationImportPort {
        final Set<String> existing = new HashSet<>();
        List<CaseResult> saved;
        String savedSource;
        LocalDateTime savedAt;

        @Override public boolean exists(String batch) { return existing.contains(batch); }
        @Override public String save(LocalDateTime measuredAt, String source, List<CaseResult> results) {
            savedAt = measuredAt;
            savedSource = source;
            saved = results;
            existing.add(measuredAt.toString());
            return measuredAt.toString();
        }
    }

    private final FakePort port = new FakePort();
    private final EvaluationImportService service = new EvaluationImportServiceImpl(port);

    private static CaseResult result(String model, String caseName, String verdict, long ms) {
        boolean ok = "CORRECT".equals(verdict);
        boolean error = "ERROR".equals(verdict);
        return new CaseResult(model, caseName, "prompt", EXPECTED, error ? List.of() : ok ? EXPECTED : List.of("getBattleState", "heal"),
                ok, verdict, ms, error ? null : "respuesta", error ? "Error al ejecutar el modelo '" + model + "'" : null);
    }

    /** Un resumen exacto de esas corridas, calculado como lo hace la aplicación. */
    private static EvaluationReport report(List<CaseResult> results) {
        Map<String, ModelSummary> byModel = new LinkedHashMap<>();
        for (String model : results.stream().map(CaseResult::model).distinct().toList()) {
            List<CaseResult> mine = results.stream().filter(r -> r.model().equals(model)).toList();
            int correct = (int) mine.stream().filter(CaseResult::correct).count();
            long total = mine.stream().mapToLong(CaseResult::executionTimeMs).sum();
            byModel.put(model, new ModelSummary(mine.size(), correct, Math.round(100.0 * correct / mine.size()) / 100.0, total / mine.size(), total));
        }
        return new EvaluationReport(results, byModel);
    }

    /** 2 modelos x 2 casos x 2 repeticiones, con un acierto, un fallo y un error. */
    private static List<CaseResult> complete() {
        List<CaseResult> rs = new ArrayList<>();
        for (String model : List.of("gemma4:e2b", "gemma4:e4b")) {
            rs.add(result(model, "caso-a", "CORRECT", 5000));
            rs.add(result(model, "caso-a#2", "CORRECT", 5200));
            rs.add(result(model, "caso-b", "WRONG_TOOL", 6000));
            rs.add(result(model, "caso-b#2", model.endsWith("e4b") ? "ERROR" : "WRONG_TOOL", 6100));
        }
        return rs;
    }

    private List<String> problemsOf(EvaluationReport report) {
        InvalidEvaluationException e = assertThrows(InvalidEvaluationException.class, () -> service.importEvaluation(report, AT, SOURCE));
        assertNull(port.saved, "si no es válida no se guarda nada");
        return e.problems();
    }

    @Test
    void unaEvaluacionCompletaYCoherenteSeGuardaConSuProcedencia() {
        EvaluationImportResult r = service.importEvaluation(report(complete()), AT, SOURCE);

        assertEquals("2026-11-20T11:59:01.552", r.batch());
        assertEquals(8, r.runs());
        assertEquals(1, r.errorRuns());
        assertEquals(4, r.aggregateRows(), "2 modelos x 2 casos; el error no entra en los agregados pero el caso sigue teniendo otras corridas");
        assertEquals(SOURCE, port.savedSource);
        assertEquals(AT, port.savedAt);
        assertEquals(8, port.saved.size(), "se guardan todas las corridas, incluida la que terminó en error");
    }

    @Test
    void siFaltaUnaRepeticionNoSeGuardaNadaYSeDiceCual() {
        List<CaseResult> rs = complete();
        rs.removeIf(r -> r.model().equals("gemma4:e4b") && r.caseName().equals("caso-a#2"));

        List<String> problems = problemsOf(report(rs));

        assertTrue(problems.stream().anyMatch(p -> p.contains("gemma4:e4b") && p.contains("caso-a") && p.contains("falta la repetición 2")), problems.toString());
    }

    @Test
    void siLosTotalesDelResumenNoCoincidenConLasCorridasNoSeGuardaNada() {
        List<CaseResult> rs = complete();
        EvaluationReport honest = report(rs);
        Map<String, ModelSummary> lying = new LinkedHashMap<>(honest.byModel());
        ModelSummary e2b = lying.get("gemma4:e2b");
        lying.put("gemma4:e2b", new ModelSummary(e2b.cases(), e2b.correct() + 1, e2b.accuracy(), e2b.avgTimeMs(), e2b.totalTimeMs() + 10));

        List<String> problems = problemsOf(new EvaluationReport(rs, lying));

        assertTrue(problems.stream().anyMatch(p -> p.contains("el resumen dice 3 aciertos y las corridas suman 2")), problems.toString());
        assertTrue(problems.stream().anyMatch(p -> p.contains("ms en total")), problems.toString());
    }

    @Test
    void unAciertoQueNoCoincideConSuVeredictoOUnErrorSinMensajeNoSeAceptan() {
        List<CaseResult> rs = complete();
        CaseResult bad = rs.get(2);   // WRONG_TOOL marcado como acierto
        rs.set(2, new CaseResult(bad.model(), bad.caseName(), bad.prompt(), bad.expectedTools(), bad.actualTools(), true, bad.verdict(), bad.executionTimeMs(), bad.message(), null));
        CaseResult err = rs.get(7);   // ERROR sin decir el error
        rs.set(7, new CaseResult(err.model(), err.caseName(), err.prompt(), err.expectedTools(), err.actualTools(), false, "ERROR", err.executionTimeMs(), null, null));

        List<String> problems = problemsOf(report(rs));

        assertTrue(problems.stream().anyMatch(p -> p.contains("«acierto» no coincide con el veredicto WRONG_TOOL")), problems.toString());
        assertTrue(problems.stream().anyMatch(p -> p.contains("terminó en ERROR pero no dice el error")), problems.toString());
    }

    @Test
    void unaRepeticionDuplicadaOCasosDistintosPorModeloNoSeAceptan() {
        List<CaseResult> rs = complete();
        rs.add(result("gemma4:e2b", "caso-a#2", "CORRECT", 5300));                       // duplicada
        rs.removeIf(r -> r.model().equals("gemma4:e4b") && r.caseName().startsWith("caso-b"));   // e4b sin caso-b

        List<String> problems = problemsOf(report(rs));

        assertTrue(problems.stream().anyMatch(p -> p.contains("repetición duplicada")), problems.toString());
        assertTrue(problems.stream().anyMatch(p -> p.contains("no tiene los mismos casos")), problems.toString());
    }

    @Test
    void laMismaEvaluacionNoSeImportaDosVecesNiSeSobrescribe() {
        service.importEvaluation(report(complete()), AT, SOURCE);
        port.saved = null;

        List<String> problems = problemsOf(report(complete()));

        assertTrue(problems.stream().anyMatch(p -> p.contains("ya hay una medición guardada con la clave")), problems.toString());
    }

    @Test
    void sinProcedenciaOSinFechaNoSeGuarda() {
        InvalidEvaluationException e = assertThrows(InvalidEvaluationException.class,
                () -> service.importEvaluation(report(complete()), null, " "));
        assertTrue(e.problems().stream().anyMatch(p -> p.contains("falta la procedencia")));
        assertTrue(e.problems().stream().anyMatch(p -> p.contains("cuándo terminó")));
        assertNull(port.saved);
    }

    @Test
    void unaEvaluacionVaciaNoSeGuarda() {
        assertThrows(InvalidEvaluationException.class, () -> service.importEvaluation(new EvaluationReport(List.of(), Map.of()), AT, SOURCE));
        assertNull(port.saved);
    }
}
