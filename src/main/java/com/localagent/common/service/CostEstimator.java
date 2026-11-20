package com.localagent.common.service;

import com.localagent.common.dto.CostEstimate;
import com.localagent.common.model.TokenUsage;

import java.util.Optional;

/** Convierte el consumo de una consulta en un costo estimado. Vacío si no hay nada configurado que estimar. */
public interface CostEstimator {

    Optional<CostEstimate> estimate(TokenUsage usage, long executionTimeMs);
}
