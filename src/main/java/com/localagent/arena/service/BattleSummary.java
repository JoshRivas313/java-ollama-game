package com.localagent.arena.service;

import com.localagent.common.service.TokenUsage;

/**
 * El resumen de una batalla terminada. {@code winner} y {@code rounds} los pone el servidor (es lo que pasó de verdad);
 * el resto lo escribió el modelo. {@code modelWinner} es quién dijo el modelo que ganó y {@code winnerVerified} dice si
 * coincide con la realidad.
 */
public record BattleSummary(String winner, int rounds, String bestMove, String keyMoment, String advice,
                            String modelWinner, boolean winnerVerified, String model, long executionTimeMs,
                            TokenUsage tokens) {
}
