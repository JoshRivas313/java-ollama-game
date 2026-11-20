package com.localagent.arena.repository.impl;

import com.localagent.arena.model.BenchmarkRecord;
import com.localagent.arena.model.RunRecord;
import com.localagent.arena.repository.MeasurementJpaRepository;
import com.localagent.arena.repository.MeasurementRunJpaRepository;
import com.localagent.arena.repository.entity.MeasurementRunEntity;
import com.localagent.arena.service.EvaluationHistoryPort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Lee las mediciones guardadas sin llamar al modelo: solo consulta SQLite. */
@Component
public class EvaluationHistoryPortImpl implements EvaluationHistoryPort {

    private final MeasurementJpaRepository measurements;
    private final MeasurementRunJpaRepository runs;

    public EvaluationHistoryPortImpl(MeasurementJpaRepository measurements, MeasurementRunJpaRepository runs) {
        this.measurements = measurements;
        this.runs = runs;
    }

    @Override
    @Transactional(readOnly = true)
    public List<BenchmarkRecord> allMeasurements() {
        return measurements.findAllByOrderByIdAsc().stream()
                .map(m -> new BenchmarkRecord(m.getBatch(), m.getMeasuredAt(), m.getModel(), m.getCaseName(), m.getRuns(), m.getCorrect(), m.getAvgMs()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<RunRecord> runsOf(String batch) {
        return runs.findByBatchOrderByIdAsc(batch).stream().map(EvaluationHistoryPortImpl::toRecord).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, String> sourcesOfBatchesWithRuns() {
        Map<String, String> out = new LinkedHashMap<>();
        for (Object[] row : runs.batchSources()) {
            out.put((String) row[0], (String) row[1]);
        }
        return out;
    }

    private static RunRecord toRecord(MeasurementRunEntity r) {
        return new RunRecord(r.getBatch(), r.getModel(), r.getCaseName(), r.getRunIndex(), split(r.getExpectedTools()), split(r.getActualTools()),
                r.getVerdict(), r.isCorrect(), r.getDurationMs(), r.getError(), r.getAnswer(), r.getSource());
    }

    private static List<String> split(String tools) {
        return tools == null || tools.isBlank() ? List.of() : Arrays.asList(tools.split(","));
    }
}
