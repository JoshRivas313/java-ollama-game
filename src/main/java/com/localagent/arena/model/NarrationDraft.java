package com.localagent.arena.model;

import com.localagent.common.model.TokenUsage;

/** Lo que el modelo dijo de la batalla. Es un dato no confiable: el servidor lo contrasta con lo que pasó de verdad. */
public record NarrationDraft(String winner, String bestMove, String keyMoment, String advice, String model, TokenUsage usage) {
}
