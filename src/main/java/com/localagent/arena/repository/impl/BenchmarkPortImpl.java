package com.localagent.arena.repository.impl;

import com.localagent.arena.model.BenchmarkRecord;
import com.localagent.arena.repository.MeasurementJpaRepository;
import com.localagent.arena.service.BenchmarkPort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Devuelve la medición más reciente guardada. */
@Component
public class BenchmarkPortImpl implements BenchmarkPort {

    private final MeasurementJpaRepository repository;

    public BenchmarkPortImpl(MeasurementJpaRepository repository) {
        this.repository = repository;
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
