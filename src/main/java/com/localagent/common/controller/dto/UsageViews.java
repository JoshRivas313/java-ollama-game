package com.localagent.common.controller.dto;

import com.localagent.agent.controller.dto.AgentResponse;

import com.localagent.common.service.CostEstimator;
import com.localagent.agent.service.Stage;
import com.localagent.common.service.TokenUsage;

import java.util.List;

/** Cómo se ven en la API el consumo y los pasos del servidor; los comparten la consulta, la boleta y la imagen. */
public final class UsageViews {

    private UsageViews() {
    }

    public static AgentResponse.Tokens tokens(TokenUsage usage) {
        return usage == null ? null : new AgentResponse.Tokens(usage.promptTokens(), usage.completionTokens(), usage.totalTokens());
    }

    public static AgentResponse.Cost cost(CostEstimator costs, TokenUsage usage, long executionTimeMs) {
        return costs.estimate(usage, executionTimeMs)
                .map(c -> new AgentResponse.Cost(c.currency(), c.local(), c.cloud(), true)).orElse(null);
    }

    public static List<StageView> stages(List<Stage> stages) {
        return stages.stream().map(s -> new StageView(s.name(), s.ms())).toList();
    }

    public record StageView(String name, long ms) {
    }
}
