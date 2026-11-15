package com.localagent.arena.service;

/** El resumen de un modelo en todas las rondas del duelo. */
public record DuelSummary(String model, int runs, int clean, int blocked, int noMove, long avgMs, long avgTokens) {
}
