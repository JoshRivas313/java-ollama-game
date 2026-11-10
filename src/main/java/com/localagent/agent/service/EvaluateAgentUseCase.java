package com.localagent.agent.service;


import java.util.List;

public interface EvaluateAgentUseCase {

    /** Casos que se usan cuando la petición no trae los suyos. */
    List<EvaluationCase> defaultCases();

    /** Ejecuta cada caso con cada modelo (secuencialmente) y compara tools esperadas vs. reales. */
    EvaluationReport evaluate(List<EvaluationCase> cases, List<String> models);
}
