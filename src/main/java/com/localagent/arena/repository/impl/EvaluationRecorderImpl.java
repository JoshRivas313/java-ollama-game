package com.localagent.arena.repository.impl;

import com.localagent.agent.dto.EvaluationReport.CaseResult;
import com.localagent.agent.service.EvaluationRecorder;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/** Guarda lo que mide una evaluación: los agregados por modelo y caso, y el detalle de cada repetición. */
@Component
public class EvaluationRecorderImpl implements EvaluationRecorder {

    private final MeasurementWriter writer;
    private final Clock clock;

    public EvaluationRecorderImpl(MeasurementWriter writer, Clock clock) {
        this.writer = writer;
        this.clock = clock;
    }

    @Override
    public void record(List<CaseResult> results, int runs) {
        writer.write(LocalDateTime.now(clock), MeasurementWriter.APPLICATION, results);
    }
}
