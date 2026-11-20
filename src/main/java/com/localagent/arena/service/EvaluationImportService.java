package com.localagent.arena.service;

import com.localagent.agent.dto.EvaluationReport;
import com.localagent.arena.dto.EvaluationImportResult;

import java.time.LocalDateTime;

/**
 * Guarda una evaluación que ya se hizo, SIN ejecutar el modelo y solo si es completa y coherente. Nunca modifica ni borra lo que
 * hay guardado: añade una medición nueva con su procedencia.
 */
public interface EvaluationImportService {

    /**
     * @param report     la respuesta original de la evaluación (resultados y resumen por modelo)
     * @param measuredAt cuándo terminó la evaluación (hora local)
     * @param source     de dónde sale (archivo y huella); queda guardado junto a cada repetición
     * @throws com.localagent.arena.model.InvalidEvaluationException si está incompleta, no cuadra o ya estaba guardada
     */
    EvaluationImportResult importEvaluation(EvaluationReport report, LocalDateTime measuredAt, String source);
}
