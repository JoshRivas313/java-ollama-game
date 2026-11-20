package com.localagent.agent.service;

import java.util.List;
import com.localagent.agent.dto.EvaluationCase;
import com.localagent.agent.dto.EvaluationReport;

public interface EvaluateAgentUseCase {

    /** Casos que se usan cuando la petición no trae los suyos. */
    List<EvaluationCase> defaultCases();

    /** Ejecuta cada caso con cada modelo (secuencialmente) y compara tools esperadas vs. reales. */
    EvaluationReport evaluate(List<EvaluationCase> cases, List<String> models);

    /**
     * Igual, pero repite cada caso {@code runs} veces (1 a 5). Un modelo pequeño no siempre decide igual: repetir
     * muestra con qué frecuencia falla, no solo si falló una vez. Las repeticiones se nombran {@code caso#2}, {@code caso#3}…
     */
    default EvaluationReport evaluate(List<EvaluationCase> cases, List<String> models, int runs) {
        return evaluate(cases, models);
    }
}
