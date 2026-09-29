package com.localagent.application.dto;

import java.util.List;
import java.util.Map;

public record AgentResult(String message, AgentIntent intent, String model, String thinking,
                          List<String> toolsUsed, long executionTimeMs,
                          Map<String, Object> data, List<String> toolErrors) {

    public boolean success() {
        return toolErrors.isEmpty();
    }
}
