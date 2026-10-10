package com.localagent.application;

import com.localagent.application.dto.AgentIntent;
import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.AgentResult;
import com.localagent.application.dto.EvaluationCase;
import com.localagent.application.dto.EvaluationReport;
import com.localagent.application.dto.ModelStatus;
import com.localagent.application.port.in.AskAgentUseCase;
import com.localagent.application.usecase.EvaluateAgentUseCaseImpl;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EvaluateAgentUseCaseTest {

    /** Agente falso que siempre usa las tools indicadas. */
    private static AskAgentUseCase fake(List<String> tools) {
        return new AskAgentUseCase() {
            public AgentResult ask(String message, AgentOptions options, com.localagent.application.dto.ProgressListener listener) {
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
        // 6 casos por defecto; 3 esperan exactamente getLowStockProducts
        assertEquals(6, r.byModel().get("m1").cases());
        assertEquals(3, r.byModel().get("m1").correct());
    }
}
