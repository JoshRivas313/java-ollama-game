package com.localagent.arena.service.impl;

import com.localagent.agent.dto.EvaluationReport;
import com.localagent.agent.dto.EvaluationReport.CaseResult;
import com.localagent.agent.dto.EvaluationReport.ModelSummary;
import com.localagent.arena.dto.EvaluationImportResult;
import com.localagent.arena.model.InvalidEvaluationException;
import com.localagent.arena.service.EvaluationImportPort;
import com.localagent.arena.service.EvaluationImportService;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Valida una evaluación ya hecha antes de guardarla: que no le falte ninguna repetición, que cada veredicto sea coherente y que los totales
 * del resumen coincidan con la suma de las corridas individuales. Si algo no cuadra, no guarda nada y dice todos los problemas a la vez.
 */
public class EvaluationImportServiceImpl implements EvaluationImportService {

    private static final Set<String> VERDICTS = Set.of("CORRECT", "WRONG_TOOL", "MISSING_TOOL", "UNNECESSARY_TOOL", "ERROR");
    private static final Pattern CASE_NAME = Pattern.compile("^([^#]+)(?:#(\\d+))?$");

    private final EvaluationImportPort port;

    public EvaluationImportServiceImpl(EvaluationImportPort port) {
        this.port = port;
    }

    @Override
    public EvaluationImportResult importEvaluation(EvaluationReport report, LocalDateTime measuredAt, String source) {
        List<String> problems = new ArrayList<>(validate(report));
        if (measuredAt == null) {
            problems.add("falta cuándo terminó la evaluación");
        }
        if (source == null || source.isBlank()) {
            problems.add("falta la procedencia: una evaluación importada tiene que decir de dónde sale");
        }
        String batch = measuredAt == null ? null : measuredAt.toString();
        if (batch != null && port.exists(batch)) {
            problems.add("ya hay una medición guardada con la clave «" + batch + "»: no se duplica ni se sobrescribe");
        }
        if (!problems.isEmpty()) {
            throw new InvalidEvaluationException(problems);
        }
        String saved = port.save(measuredAt, source, report.results());
        int errors = (int) report.results().stream().filter(r -> "ERROR".equals(r.verdict())).count();
        Set<String> aggregates = new HashSet<>();
        report.results().stream().filter(r -> !"ERROR".equals(r.verdict()))
                .forEach(r -> aggregates.add(r.model() + "::" + CASE_NAME.matcher(r.caseName()).replaceFirst("$1")));
        return new EvaluationImportResult(saved, report.results().size(), errors, aggregates.size(), source);
    }

    /** Todos los problemas de completitud y coherencia; vacío si la evaluación es válida. */
    static List<String> validate(EvaluationReport report) {
        List<String> problems = new ArrayList<>();
        List<CaseResult> results = report == null || report.results() == null ? List.of() : report.results();
        if (results.isEmpty()) {
            problems.add("no trae ninguna corrida");
            return problems;
        }
        Map<String, Map<String, TreeSet<Integer>>> repetitions = new LinkedHashMap<>();   // modelo -> caso -> repeticiones
        for (int i = 0; i < results.size(); i++) {
            CaseResult r = results.get(i);
            String where = "corrida " + (i + 1);
            if (isBlank(r.model()) || isBlank(r.caseName())) {
                problems.add(where + ": falta el modelo o el caso");
                continue;
            }
            where += " (" + r.model() + ", " + r.caseName() + ")";
            if (!VERDICTS.contains(r.verdict())) {
                problems.add(where + ": veredicto desconocido «" + r.verdict() + "»");
            }
            if (r.correct() != "CORRECT".equals(r.verdict())) {
                problems.add(where + ": «acierto» no coincide con el veredicto " + r.verdict());
            }
            if (r.executionTimeMs() <= 0) {
                problems.add(where + ": la duración no es positiva");
            }
            if (r.expectedTools() == null || r.actualTools() == null) {
                problems.add(where + ": faltan las herramientas esperadas o las usadas");
            }
            if ("ERROR".equals(r.verdict()) && isBlank(r.error())) {
                problems.add(where + ": terminó en ERROR pero no dice el error");
            }
            Matcher m = CASE_NAME.matcher(r.caseName());
            if (!m.matches()) {
                problems.add(where + ": el nombre del caso no tiene el formato «caso» o «caso#n»");
                continue;
            }
            int index = m.group(2) == null ? 1 : Integer.parseInt(m.group(2));
            if (!repetitions.computeIfAbsent(r.model(), k -> new LinkedHashMap<>()).computeIfAbsent(m.group(1), k -> new TreeSet<>()).add(index)) {
                problems.add(where + ": repetición duplicada");
            }
        }
        checkRepetitions(repetitions, problems);
        checkSummary(report, results, problems);
        return problems;
    }

    /**
     * Cada caso de cada modelo debe traer las repeticiones 1..n sin huecos, donde n es la repetición más alta que aparece en cualquier caso,
     * y todos los modelos deben traer los mismos casos. Así una repetición que falta en un solo caso se nombra.
     */
    private static void checkRepetitions(Map<String, Map<String, TreeSet<Integer>>> repetitions, List<String> problems) {
        int last = repetitions.values().stream().flatMap(c -> c.values().stream()).mapToInt(TreeSet::last).max().orElse(0);
        Set<String> firstCases = null;
        for (Map.Entry<String, Map<String, TreeSet<Integer>>> model : repetitions.entrySet()) {
            if (firstCases == null) {
                firstCases = model.getValue().keySet();
            } else if (!firstCases.equals(model.getValue().keySet())) {
                problems.add(model.getKey() + ": no tiene los mismos casos que los demás modelos");
            }
            for (Map.Entry<String, TreeSet<Integer>> c : model.getValue().entrySet()) {
                for (int expected = 1; expected <= last; expected++) {
                    if (!c.getValue().contains(expected)) {
                        problems.add(model.getKey() + ", " + c.getKey() + ": falta la repetición " + expected + " (trae " + c.getValue() + ")");
                    }
                }
            }
        }
    }

    /** Los totales declarados por modelo tienen que coincidir con la suma de sus corridas individuales. */
    private static void checkSummary(EvaluationReport report, List<CaseResult> results, List<String> problems) {
        Map<String, ModelSummary> declared = report.byModel();
        if (declared == null || declared.isEmpty()) {
            problems.add("falta el resumen por modelo con el que comparar los totales");
            return;
        }
        Map<String, List<CaseResult>> byModel = new LinkedHashMap<>();
        results.stream().filter(r -> !isBlank(r.model())).forEach(r -> byModel.computeIfAbsent(r.model(), k -> new ArrayList<>()).add(r));
        if (!declared.keySet().equals(byModel.keySet())) {
            problems.add("el resumen habla de los modelos " + declared.keySet() + " y las corridas de " + byModel.keySet());
        }
        byModel.forEach((model, list) -> {
            ModelSummary s = declared.get(model);
            if (s == null) {
                return;
            }
            int correct = (int) list.stream().filter(CaseResult::correct).count();
            long total = list.stream().mapToLong(CaseResult::executionTimeMs).sum();
            if (s.cases() != list.size()) {
                problems.add(model + ": el resumen dice " + s.cases() + " corridas y hay " + list.size());
            }
            if (s.correct() != correct) {
                problems.add(model + ": el resumen dice " + s.correct() + " aciertos y las corridas suman " + correct);
            }
            if (s.totalTimeMs() != total) {
                problems.add(model + ": el resumen dice " + s.totalTimeMs() + " ms en total y las corridas suman " + total);
            }
            if (!list.isEmpty() && s.avgTimeMs() != total / list.size()) {
                problems.add(model + ": el tiempo medio del resumen (" + s.avgTimeMs() + " ms) no es el total entre las corridas (" + total / list.size() + " ms)");
            }
            if (!list.isEmpty() && Math.abs(s.accuracy() - Math.round(100.0 * correct / list.size()) / 100.0) > 1e-9) {
                problems.add(model + ": la proporción de aciertos del resumen (" + s.accuracy() + ") no coincide con " + correct + " de " + list.size());
            }
        });
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
