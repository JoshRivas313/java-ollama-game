package com.localagent.arena.model;

/**
 * Algo que pasó en la batalla.
 *
 * @param move   la jugada, o null si el turno se perdió
 * @param amount daño causado o vida recuperada (0 si no aplica)
 * @param skipped true si el turno se perdió sin jugar
 */
public record TurnEvent(int round, Side actor, Move move, int amount, boolean skipped, String text) {
}
