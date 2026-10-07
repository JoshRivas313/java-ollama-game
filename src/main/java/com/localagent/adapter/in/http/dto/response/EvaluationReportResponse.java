package com.localagent.adapter.in.http.dto.response;

import com.localagent.application.dto.EvaluationReport;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record EvaluationReportResponse(List<CaseResult> results, Map<String, ModelSummary> byModel) {

    public record CaseResult(String model, String caseName, String prompt, List<String> expectedTools,
                             List<String> actualTools, boolean correct,
                             @Schema(description = "CORRECT, WRONG_TOOL, MISSING_TOOL, UNNECESSARY_TOOL o ERROR") String verdict,
                             long executionTimeMs, String message, String error) {
    }

    public record ModelSummary(int cases, int correct, double accuracy, long avgTimeMs, long totalTimeMs) {
    }

    public static EvaluationReportResponse from(EvaluationReport r) {
        Map<String, ModelSummary> byModel = new LinkedHashMap<>();
        r.byModel().forEach((model, s) -> byModel.put(model,
                new ModelSummary(s.cases(), s.correct(), s.accuracy(), s.avgTimeMs(), s.totalTimeMs())));
        return new EvaluationReportResponse(r.results().stream().map(c -> new CaseResult(c.model(), c.caseName(), c.prompt(),
                c.expectedTools(), c.actualTools(), c.correct(), c.verdict(), c.executionTimeMs(), c.message(), c.error())).toList(),
                byModel);
    }
}
