package com.localagent.arena.repository.impl;

import com.localagent.agent.dto.EvaluationReport.CaseResult;
import com.localagent.arena.repository.MeasurementJpaRepository;
import com.localagent.arena.repository.MeasurementRunJpaRepository;
import com.localagent.arena.service.EvaluationImportPort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Component
public class EvaluationImportPortImpl implements EvaluationImportPort {

    private final MeasurementWriter writer;
    private final MeasurementJpaRepository measurements;
    private final MeasurementRunJpaRepository runs;

    public EvaluationImportPortImpl(MeasurementWriter writer, MeasurementJpaRepository measurements, MeasurementRunJpaRepository runs) {
        this.writer = writer;
        this.measurements = measurements;
        this.runs = runs;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean exists(String batch) {
        return measurements.existsByBatch(batch) || runs.existsByBatch(batch);
    }

    @Override
    public String save(LocalDateTime measuredAt, String source, List<CaseResult> results) {
        return writer.write(measuredAt, source, results);
    }
}
