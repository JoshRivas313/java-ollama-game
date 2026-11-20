package com.localagent.arena.repository.impl;

import com.localagent.agent.dto.EvaluationReport.CaseResult;
import com.localagent.agent.service.EvaluationRecorder;
import com.localagent.arena.repository.MeasurementJpaRepository;
import com.localagent.arena.repository.entity.MeasurementEntity;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Guarda lo que mide una evaluación: una fila por modelo y caso. */
@Component
public class EvaluationRecorderImpl implements EvaluationRecorder {

    private final MeasurementJpaRepository repository;
    private final Clock clock;

    public EvaluationRecorderImpl(MeasurementJpaRepository repository, Clock clock) {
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
}
