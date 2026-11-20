package com.localagent.arena.service.impl;

import com.localagent.arena.dto.EvaluationBatch;
import com.localagent.arena.dto.EvaluationBatch.ModelTotals;
import com.localagent.arena.dto.EvaluationDetail;
import com.localagent.arena.dto.EvaluationDetail.CaseDetail;
import com.localagent.arena.dto.EvaluationDetail.ModelDetail;
import com.localagent.arena.dto.EvaluationDetail.RunDetail;
import com.localagent.arena.model.BenchmarkRecord;
import com.localagent.arena.model.RunRecord;
import com.localagent.arena.service.EvaluationHistoryPort;
import com.localagent.arena.service.EvaluationHistoryService;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Convierte lo guardado en lo que se enseña. Si una medición conserva el detalle de cada repetición, los totales salen de ahí (incluyendo
 * las corridas que terminaron en error, que no cuentan como acierto); si solo guardó agregados, salen de los agregados y se dice que no hay
 * detalle. Nunca llama al modelo.
 */
public class EvaluationHistoryServiceImpl implements EvaluationHistoryService {

    private final EvaluationHistoryPort port;

    public EvaluationHistoryServiceImpl(EvaluationHistoryPort port) {
        this.port = port;
    }

    @Override
    public List<EvaluationBatch> list() {
        Map<String, List<BenchmarkRecord>> aggregates = groupByBatch(port.allMeasurements());
        Map<String, String> sources = port.sourcesOfBatchesWithRuns();
        Map<String, EvaluationBatch> out = new LinkedHashMap<>();
        aggregates.forEach((batch, rows) -> out.put(batch, summary(batch, rows, sources)));
        sources.keySet().forEach(batch -> out.computeIfAbsent(batch, b -> summary(b, List.of(), sources)));   // detalle sin agregados: no debería pasar
        return out.values().stream().sorted(Comparator.comparing(EvaluationBatch::measuredAt).thenComparing(EvaluationBatch::batch).reversed()).toList();
    }

    @Override
    public Optional<EvaluationDetail> detail(String batch) {
        List<BenchmarkRecord> rows = groupByBatch(port.allMeasurements()).getOrDefault(batch, List.of());
        List<RunRecord> runs = port.runsOf(batch);
        if (rows.isEmpty() && runs.isEmpty()) {
            return Optional.empty();
        }
        String measuredAt = rows.isEmpty() ? batch : rows.get(0).measuredAt().toString();
        if (runs.isEmpty()) {
            return Optional.of(new EvaluationDetail(batch, measuredAt, false, null, aggregateModels(rows)));
        }
        return Optional.of(new EvaluationDetail(batch, measuredAt, true, runs.get(0).source(), detailedModels(runs)));
    }

    private EvaluationBatch summary(String batch, List<BenchmarkRecord> rows, Map<String, String> sources) {
        boolean detailed = sources.containsKey(batch);
        String measuredAt = rows.isEmpty() ? batch : rows.get(0).measuredAt().toString();
        List<ModelTotals> models = (detailed ? detailedModels(port.runsOf(batch)) : aggregateModels(rows)).stream()
                .map(m -> new ModelTotals(m.model(), m.correct(), m.runs(), m.errors(), m.avgMs())).toList();
        return new EvaluationBatch(batch, measuredAt, detailed, sources.get(batch), models);
    }

    private static Map<String, List<BenchmarkRecord>> groupByBatch(List<BenchmarkRecord> all) {
        Map<String, List<BenchmarkRecord>> out = new LinkedHashMap<>();
        all.forEach(r -> out.computeIfAbsent(r.batch(), k -> new ArrayList<>()).add(r));
        return out;
    }

    /** Solo agregados: cuántas veces acertó cada modelo en cada caso y el tiempo medio; no hay repeticiones que enseñar. */
    private static List<ModelDetail> aggregateModels(List<BenchmarkRecord> rows) {
        Map<String, List<BenchmarkRecord>> byModel = new LinkedHashMap<>();
        rows.forEach(r -> byModel.computeIfAbsent(r.model(), k -> new ArrayList<>()).add(r));
        List<ModelDetail> models = new ArrayList<>();
        byModel.forEach((model, list) -> {
            int runs = list.stream().mapToInt(BenchmarkRecord::runs).sum();
            int correct = list.stream().mapToInt(BenchmarkRecord::correct).sum();
            long weighted = list.stream().mapToLong(r -> r.avgMs() * r.runs()).sum();
            List<CaseDetail> cases = list.stream()
                    .map(r -> new CaseDetail(r.caseName(), List.of(), r.runs(), r.correct(), r.avgMs(), List.of())).toList();
            models.add(new ModelDetail(model, correct, runs, 0, runs == 0 ? 0 : weighted / runs, cases));
        });
        return models;
    }

    /** Con detalle: todo sale de las repeticiones guardadas. El tiempo medio no cuenta las corridas que terminaron en error. */
    private static List<ModelDetail> detailedModels(List<RunRecord> runs) {
        Map<String, List<RunRecord>> byModel = new LinkedHashMap<>();
        runs.forEach(r -> byModel.computeIfAbsent(r.model(), k -> new ArrayList<>()).add(r));
        List<ModelDetail> models = new ArrayList<>();
        byModel.forEach((model, list) -> {
            Map<String, List<RunRecord>> byCase = new LinkedHashMap<>();
            list.forEach(r -> byCase.computeIfAbsent(r.caseName(), k -> new ArrayList<>()).add(r));
            List<CaseDetail> cases = new ArrayList<>();
            byCase.forEach((name, reps) -> {
                List<RunRecord> sorted = reps.stream().sorted(Comparator.comparingInt(RunRecord::runIndex)).toList();
                List<RunDetail> details = sorted.stream().map(r -> new RunDetail(r.runIndex(), r.expectedTools(), r.actualTools(), r.verdict(),
                        r.correct(), r.durationMs(), r.error())).toList();
                cases.add(new CaseDetail(name, sorted.get(0).expectedTools(), sorted.size(), (int) sorted.stream().filter(RunRecord::correct).count(),
                        averageMs(sorted), details));
            });
            models.add(new ModelDetail(model, (int) list.stream().filter(RunRecord::correct).count(), list.size(),
                    (int) list.stream().filter(RunRecord::failed).count(), averageMs(list), cases));
        });
        return models;
    }

    private static long averageMs(List<RunRecord> runs) {
        List<RunRecord> valid = runs.stream().filter(r -> !r.failed()).toList();
        return valid.isEmpty() ? 0 : valid.stream().mapToLong(RunRecord::durationMs).sum() / valid.size();
    }
}
