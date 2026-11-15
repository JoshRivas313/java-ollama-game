package com.localagent.arena.model;

/**
 * Algo que pasó en la batalla.
 *
 * @param move   la jugada, o null si fue un objeto o el turno se perdió
 * @param item   el objeto de la mochila que se usó, o null
 * @param amount daño causado o vida recuperada (0 si no aplica)
 * @param skipped true si el turno se perdió sin jugar
 */
public record TurnEvent(int round, Side actor, Move move, Item item, int amount, boolean skipped, String text) {
}
