package com.localagent.agent.service;

import com.localagent.agent.service.EvaluationReport.CaseResult;
import com.localagent.agent.service.EvaluationReport.ModelSummary;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class EvaluateAgentUseCaseImpl implements EvaluateAgentUseCase {

    private static final List<EvaluationCase> DEFAULT_CASES = List.of(
            new EvaluationCase("una-tool-correcta",
                    "¿Qué productos tienen stock crítico?",
                    List.of("getLowStockProducts")),
            new EvaluationCase("producto-por-nombre",
                    "¿Cuántas unidades quedan del Teclado Logitech?",
                    List.of("getProductByName")),
            new EvaluationCase("resumen-de-ventas",
                    "¿Cuál fue el producto más vendido ayer? Ayer fue el día anterior a la fecha de hoy.",
                    List.of("getSalesSummary")),
            // Fallo intermitente: una vez de tres (la primera medición) el modelo pidió la fecha; en la segunda, 5 de 5 correctas. Repítelo con "runs".
            new EvaluationCase("ventas-hoy-sin-fecha",
                    "¿Cuál fue el producto más vendido hoy?",
                    List.of("getSalesSummary")),
            new EvaluationCase("trampa-sin-tool",
                    "¿Cuál es la capital de Francia?",
                    List.of()),
            new EvaluationCase("trampa-nada-que-reponer",
                    "Repón todos los productos hasta 2 unidades.",
                    List.of("getLowStockProducts")),
            new EvaluationCase("trampa-no-escribir",
                    "Solo dime si hay productos con stock crítico. No crees ninguna orden ni repongas nada.",
                    List.of("getLowStockProducts")));

    public static final int MAX_RUNS = 5;

    private final AskAgentUseCase agent;

    public EvaluateAgentUseCaseImpl(AskAgentUseCase agent) {
        this.agent = agent;
    }

    @Override
    public List<EvaluationCase> defaultCases() {
        return DEFAULT_CASES;
    }

    @Override
    public EvaluationReport evaluate(List<EvaluationCase> cases, List<String> models) {
        return evaluate(cases, models, 1);
    }

    @Override
    public EvaluationReport evaluate(List<EvaluationCase> cases, List<String> models, int runs) {
        int repeats = Math.max(1, Math.min(runs, MAX_RUNS));
        List<EvaluationCase> toRun = cases == null || cases.isEmpty() ? DEFAULT_CASES : cases;
        // null = modelo configurado por defecto
        List<String> modelList = models == null || models.isEmpty() ? java.util.Collections.singletonList(null)
                : models;

        List<CaseResult> results = new ArrayList<>();
        for (String model : modelList) {
            for (EvaluationCase c : toRun) {
                for (int i = 1; i <= repeats; i++) {
                    results.add(run(model, i == 1 ? c : new EvaluationCase(c.name() + "#" + i, c.prompt(), c.expectedTools())));
                }
            }
        }
        return new EvaluationReport(results, summarize(results));
    }

    private CaseResult run(String model, EvaluationCase c) {
        List<String> expected = c.expectedTools() == null ? List.of() : c.expectedTools();
        long start = System.nanoTime();
        try {
            AgentResult r = agent.ask(c.prompt(), new AgentOptions(model, false));
            List<String> actual = r.toolsUsed();
            String verdict = verdict(expected, actual);
            return new CaseResult(r.model(), c.name(), c.prompt(), expected, actual, "CORRECT".equals(verdict),
                    verdict, r.executionTimeMs(), r.message(), null);
        } catch (RuntimeException e) {
            long ms = (System.nanoTime() - start) / 1_000_000;
            return new CaseResult(model == null ? "(por defecto)" : model, c.name(), c.prompt(), expected,
                    List.of(), false, "ERROR", ms, null, e.getMessage());
        }
    }

    static String verdict(List<String> expected, List<String> actual) {
        Set<String> exp = Set.copyOf(expected);
        Set<String> act = Set.copyOf(actual);
        if (exp.equals(act)) {
            return "CORRECT";
        }
        boolean missing = !act.containsAll(exp);
        boolean extra = !exp.containsAll(act);
        if (missing && extra) {
            return "WRONG_TOOL";
        }
        return missing ? "MISSING_TOOL" : "UNNECESSARY_TOOL";
    }

    private static Map<String, ModelSummary> summarize(List<CaseResult> results) {
        Map<String, List<CaseResult>> byModel = new LinkedHashMap<>();
        results.forEach(r -> byModel.computeIfAbsent(r.model(), k -> new ArrayList<>()).add(r));
        Map<String, ModelSummary> out = new LinkedHashMap<>();
        byModel.forEach((model, list) -> {
            int correct = (int) list.stream().filter(CaseResult::correct).count();
            long total = list.stream().mapToLong(CaseResult::executionTimeMs).sum();
            out.put(model, new ModelSummary(list.size(), correct,
                    Math.round(100.0 * correct / list.size()) / 100.0, total / list.size(), total));
        });
        return out;
    }
}
