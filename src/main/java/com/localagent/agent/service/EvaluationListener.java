package com.localagent.agent.service;

import com.localagent.agent.dto.EvaluationReport;

import java.util.List;
import java.util.Map;

/** Quien quiere ver una evaluación avanzar: cada repetición llega en cuanto termina, en vez de esperar a que acabe todo. */
public interface EvaluationListener {

    EvaluationListener NONE = new EvaluationListener() { };

    /** Antes de empezar: cuántas repeticiones hay en total y de qué se compone (para dibujar las casillas pendientes). */
    default void started(List<String> models, List<String> cases, int runs, int total) {
    }

    /** Una repetición terminó; {@code done} de {@code total} llevan hechas. */
    default void result(EvaluationReport.CaseResult result, int done, int total) {
    }

    /** Al final, tras intentar guardar: si la medición quedó guardada y los totales por modelo. */
    default void finished(boolean saved, Map<String, EvaluationReport.ModelSummary> summary) {
    }
}
