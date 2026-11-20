package com.localagent.arena.service;

import com.localagent.arena.dto.EvaluationBatch;
import com.localagent.arena.dto.EvaluationDetail;

import java.util.List;
import java.util.Optional;

/** Consultar las evaluaciones ya guardadas, sin ejecutar ningún modelo. */
public interface EvaluationHistoryService {

    /** Todas las mediciones guardadas, la más reciente primero. */
    List<EvaluationBatch> list();

    /** Una medición con el detalle que se conservó; vacío si no existe. */
    Optional<EvaluationDetail> detail(String batch);
}
