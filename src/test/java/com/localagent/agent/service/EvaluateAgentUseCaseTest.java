package com.localagent.agent.service;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EvaluateAgentUseCaseTest {

    /** Agente falso que siempre usa las tools indicadas. */
    private static AskAgentUseCase fake(List<String> tools) {
        return new AskAgentUseCase() {
            public AgentResult ask(String message, AgentOptions options, com.localagent.agent.service.ProgressListener listener) {
                return new AgentResult("ok", AgentIntent.QUERY, options.model(), null, tools, 10, Map.of(), List.of());
            }
            public ModelStatus status() { return null; }
        };
    }

    private static String verdictFor(List<String> expected, List<String> actual) {
        EvaluationReport r = new EvaluateAgentUseCaseImpl(fake(actual))
                .evaluate(List.of(new EvaluationCase("c", "p", expected)), List.of("m"));
        return r.results().get(0).verdict();
    }

    @Test
    void classifiesToolMistakes() {
        assertEquals("CORRECT", verdictFor(List.of("a"), List.of("a")));
        assertEquals("UNNECESSARY_TOOL", verdictFor(List.of(), List.of("a")));
        assertEquals("UNNECESSARY_TOOL", verdictFor(List.of("a"), List.of("a", "createRestockOrder")));
        assertEquals("MISSING_TOOL", verdictFor(List.of("a", "b"), List.of("a")));
        assertEquals("WRONG_TOOL", verdictFor(List.of("a"), List.of("b")));
    }

    @Test
    void summarizesAccuracyPerModel() {
        EvaluationReport r = new EvaluateAgentUseCaseImpl(fake(List.of("getLowStockProducts")))
                .evaluate(null, List.of("m1"));
        // 7 casos por defecto; 3 esperan exactamente getLowStockProducts
        assertEquals(7, r.byModel().get("m1").cases());
        assertEquals(3, r.byModel().get("m1").correct());
    }

    @Test
    void repiteCadaCasoParaMedirConQueFrecuenciaFalla() {
        EvaluationReport r = new EvaluateAgentUseCaseImpl(fake(List.of("getSalesSummary")))
                .evaluate(List.of(new EvaluationCase("ventas-hoy-sin-fecha", "p", List.of("getSalesSummary"))), List.of("m"), 3);

        assertEquals(List.of("ventas-hoy-sin-fecha", "ventas-hoy-sin-fecha#2", "ventas-hoy-sin-fecha#3"),
                r.results().stream().map(EvaluationReport.CaseResult::caseName).toList());
        assertEquals(3, r.byModel().get("m").cases());
    }

    @Test
    void lasRepeticionesSeAcotanEntre1Y5() {
        EvaluateAgentUseCaseImpl uc = new EvaluateAgentUseCaseImpl(fake(List.of()));
        List<EvaluationCase> one = List.of(new EvaluationCase("c", "p", List.of()));
        assertEquals(1, uc.evaluate(one, List.of("m"), 0).results().size());
        assertEquals(5, uc.evaluate(one, List.of("m"), 99).results().size());
    }
}
