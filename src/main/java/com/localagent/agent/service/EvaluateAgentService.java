package com.localagent.agent.service;

import java.util.List;
import com.localagent.agent.dto.EvaluationCase;
import com.localagent.agent.dto.EvaluationReport;

public interface EvaluateAgentService {

    /** Casos que se usan cuando la petición no trae los suyos. */
    List<EvaluationCase> defaultCases();

    /**
     * La versión corta: unos pocos casos por defecto que cuentan la historia completa (el caso fácil, la trampa y el de criterio). Son casos
     * por defecto, así que una medición hecha con ellos también se guarda (con menos situaciones que una completa).
     */
    default List<EvaluationCase> quickCases() {
        return defaultCases();
    }

    /** Ejecuta cada caso con cada modelo (secuencialmente) y compara tools esperadas vs. reales. */
    EvaluationReport evaluate(List<EvaluationCase> cases, List<String> models);

    /**
     * Igual, pero repite cada caso {@code runs} veces (1 a 5). Un modelo pequeño no siempre decide igual: repetir
     * muestra con qué frecuencia falla, no solo si falló una vez. Las repeticiones se nombran {@code caso#2}, {@code caso#3}…
     */
    default EvaluationReport evaluate(List<EvaluationCase> cases, List<String> models, int runs) {
        return evaluate(cases, models);
    }

    /**
     * Igual que la anterior, pero avisando a {@code listener} de cada repetición en cuanto termina. Solo puede haber una evaluación en
     * directo a la vez (la batalla de pruebas es una sola). Si el hilo se interrumpe (el cliente se fue), se detiene y <b>no guarda</b> una
     * medición a medias.
     */
    default EvaluationReport evaluate(List<EvaluationCase> cases, List<String> models, int runs, EvaluationListener listener) {
        return evaluate(cases, models, runs);
    }
}
