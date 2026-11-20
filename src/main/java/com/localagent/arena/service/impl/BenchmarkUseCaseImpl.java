package com.localagent.arena.service.impl;

import com.localagent.arena.dto.BenchmarkReport.CaseBenchmark;
import com.localagent.arena.dto.BenchmarkReport.ModelBenchmark;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import com.localagent.arena.dto.BenchmarkReport;
import com.localagent.arena.model.BenchmarkRecord;
import com.localagent.arena.service.BenchmarkPort;
import com.localagent.arena.service.BenchmarkUseCase;

public class BenchmarkUseCaseImpl implements BenchmarkUseCase {

    private final BenchmarkPort port;

    public BenchmarkUseCaseImpl(BenchmarkPort port) {
        this.port = port;
    }

    @Override
    public Optional<BenchmarkReport> latest() {
        List<BenchmarkRecord> rows = port.latestBatch();
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Map<String, List<BenchmarkRecord>> byModel = new LinkedHashMap<>();
        rows.forEach(r -> byModel.computeIfAbsent(r.model(), k -> new ArrayList<>()).add(r));
        List<ModelBenchmark> models = new ArrayList<>();
        byModel.forEach((model, list) -> {
            int runs = list.stream().mapToInt(BenchmarkRecord::runs).sum();
            int correct = list.stream().mapToInt(BenchmarkRecord::correct).sum();
            long weighted = list.stream().mapToLong(r -> r.avgMs() * r.runs()).sum();
            List<CaseBenchmark> cases = list.stream()
                    .map(r -> new CaseBenchmark(r.caseName(), r.runs(), r.correct(), r.avgMs())).toList();
            models.add(new ModelBenchmark(model, correct, runs, runs == 0 ? 0 : weighted / runs, cases));
        });
        BenchmarkRecord first = rows.get(0);
        int runsPerCase = rows.stream().mapToInt(BenchmarkRecord::runs).max().orElse(0);
        return Optional.of(new BenchmarkReport(first.measuredAt().toString(), runsPerCase, List.copyOf(models)));
    }
}
