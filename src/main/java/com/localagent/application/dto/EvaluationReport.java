package com.localagent.application.dto;

import java.util.List;
import java.util.Map;

public record EvaluationReport(List<CaseResult> results, Map<String, ModelSummary> byModel) {

    /**
     * @param verdict CORRECT | WRONG_TOOL | MISSING_TOOL | UNNECESSARY_TOOL | ERROR
     */
    public record CaseResult(String model, String caseName, String prompt, List<String> expectedTools,
                             List<String> actualTools, boolean correct, String verdict, long executionTimeMs,
                             String message, String error) {
    }

    public record ModelSummary(int cases, int correct, double accuracy, long avgTimeMs, long totalTimeMs) {
    }
}
