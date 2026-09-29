package com.localagent.application.port.in;

import com.localagent.application.dto.EvaluationCase;
import com.localagent.application.dto.EvaluationReport;

import java.util.List;

public interface EvaluateAgentUseCase {

    /** Casos que se usan cuando la petición no trae los suyos. */
    List<EvaluationCase> defaultCases();

    /** Ejecuta cada caso con cada modelo (secuencialmente) y compara tools esperadas vs. reales. */
    EvaluationReport evaluate(List<EvaluationCase> cases, List<String> models);
}
