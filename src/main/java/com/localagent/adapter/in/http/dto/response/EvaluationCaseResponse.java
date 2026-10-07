package com.localagent.adapter.in.http.dto.response;

import com.localagent.application.dto.EvaluationCase;

import java.util.List;

public record EvaluationCaseResponse(String name, String prompt, List<String> expectedTools) {

    public static EvaluationCaseResponse from(EvaluationCase c) {
        return new EvaluationCaseResponse(c.name(), c.prompt(), c.expectedTools());
    }
}
