package com.localagent.agent.controller.dto;

import com.localagent.agent.service.EvaluationCase;

import java.util.List;

public record EvaluationCaseResponse(String name, String prompt, List<String> expectedTools, String scenario) {

    public static EvaluationCaseResponse from(EvaluationCase c) {
        return new EvaluationCaseResponse(c.name(), c.prompt(), c.expectedTools(), c.scenario());
    }
}
