package com.localagent.arena.service;

import java.util.List;

/**
 * Una jugada de un modelo en una ronda del duelo.
 *
 * @param verdict CLEAN (jugó sin que el servidor la frenara), BLOCKED (el servidor rechazó al menos una jugada) o NO_MOVE (no jugó)
 * @param rejected cuántas llamadas rechazó el servidor
 * @param applied  si al final se aplicó alguna jugada
 */
public record DuelRun(String model, int round, List<String> tools, int rejected, boolean applied, String moveText, long ms,
                      Integer tokens, String message, String verdict, List<String> errors) {
}
