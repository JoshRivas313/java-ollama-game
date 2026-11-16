package com.localagent.arena.service;

import java.util.List;

/**
 * Una jugada de un modelo en una ronda del duelo.
 *
 * @param verdict CLEAN (jugó sin que el servidor la frenara), BLOCKED (el servidor rechazó al menos una jugada) o NO_MOVE (no jugó)
 * @param rejected cuántas llamadas rechazó el servidor
 * @param applied  si al final se aplicó alguna jugada
 * @param choice   la PRIMERA jugada que pidió el modelo, con su argumento, por ejemplo {@code attack(golpe)} o {@code heal} (null si no pidió ninguna)
 * @param accepted si el servidor aceptó esa primera jugada
 * @param correct  si esa primera jugada es una de las correctas para la situación (lo decide {@link DuelSituation#isCorrect})
 */
public record DuelRun(String model, int round, List<String> tools, int rejected, boolean applied, String moveText, long ms,
                      Integer tokens, String message, String verdict, List<String> errors, String choice, boolean accepted, boolean correct) {
}
