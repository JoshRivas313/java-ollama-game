package com.localagent.arena.repository;

import com.localagent.arena.repository.entity.MeasurementEntity;
import com.localagent.agent.service.EvaluationRecorder;
import com.localagent.agent.service.EvaluationReport.CaseResult;
import com.localagent.arena.service.BenchmarkPort;
import com.localagent.arena.service.BenchmarkRecord;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Guarda lo que mide una evaluación (por modelo y caso) y devuelve la medición más reciente. */
@Component
public class MeasurementPersistenceAdapter implements EvaluationRecorder, BenchmarkPort {

    private final MeasurementJpaRepository repository;
    private final Clock clock;

    public MeasurementPersistenceAdapter(MeasurementJpaRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void record(List<CaseResult> results, int runs) {
        LocalDateTime at = LocalDateTime.now(clock);
        String batch = at.toString();
        // Las repeticiones se llaman «caso#2», «caso#3»…: se agrupan bajo el nombre base.
        Map<String, List<CaseResult>> groups = new LinkedHashMap<>();
        for (CaseResult r : results) {
            if (r.model() == null || "ERROR".equals(r.verdict())) {
                continue;   // un error del modelo no es una medición de criterio
            }
            String base = r.caseName().split("#")[0];
            groups.computeIfAbsent(r.model() + "::" + base, k -> new java.util.ArrayList<>()).add(r);
        }
        groups.forEach((key, list) -> {
            CaseResult first = list.get(0);
            int correct = (int) list.stream().filter(CaseResult::correct).count();
            long avg = list.stream().mapToLong(CaseResult::executionTimeMs).sum() / list.size();
            repository.save(new MeasurementEntity(batch, at, first.model(), first.caseName().split("#")[0], list.size(), correct, (int) avg));
        });
    }

    @Override
    @Transactional(readOnly = true)
    public List<BenchmarkRecord> latestBatch() {
        return repository.findFirstByOrderByMeasuredAtDescIdDesc()
                .map(last -> repository.findByBatchOrderByIdAsc(last.getBatch()).stream()
                        .map(m -> new BenchmarkRecord(m.getBatch(), m.getMeasuredAt(), m.getModel(), m.getCaseName(), m.getRuns(), m.getCorrect(), m.getAvgMs()))
                        .toList())
                .orElse(List.of());
    }
}
