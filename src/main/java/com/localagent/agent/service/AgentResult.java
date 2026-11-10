package com.localagent.agent.service;

import com.localagent.common.service.TokenUsage;

import java.util.List;
import java.util.Map;

public record AgentResult(String message, AgentIntent intent, String model, String thinking,
                          List<String> toolsUsed, long executionTimeMs,
                          Map<String, Object> data, List<String> toolErrors, List<AgentTrace.ToolCall> toolCalls,
                          TokenUsage tokens) {

    public AgentResult(String message, AgentIntent intent, String model, String thinking,
                       List<String> toolsUsed, long executionTimeMs,
                       Map<String, Object> data, List<String> toolErrors, List<AgentTrace.ToolCall> toolCalls) {
        this(message, intent, model, thinking, toolsUsed, executionTimeMs, data, toolErrors, toolCalls, null);
    }

    public AgentResult(String message, AgentIntent intent, String model, String thinking,
                       List<String> toolsUsed, long executionTimeMs,
                       Map<String, Object> data, List<String> toolErrors) {
        this(message, intent, model, thinking, toolsUsed, executionTimeMs, data, toolErrors, List.of());
    }

    public boolean success() {
        return toolErrors.isEmpty();
    }
}
