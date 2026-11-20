package com.localagent.arena.service;

import com.localagent.agent.dto.EvaluationReport.CaseResult;

import java.time.LocalDateTime;
import java.util.List;

/** Dónde se guarda una evaluación ya hecha (importación controlada). */
public interface EvaluationImportPort {

    /** Si ya hay una medición con esa clave (con agregados o con detalle). */
    boolean exists(String batch);

    /** Guarda los agregados y el detalle de cada repetición, con su procedencia. Solo añade. @return la clave de la medición */
    String save(LocalDateTime measuredAt, String source, List<CaseResult> results);
}
