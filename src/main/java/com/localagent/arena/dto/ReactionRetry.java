package com.localagent.arena.dto;

/**
 * El segundo intento de un modelo al que el servidor le frenó la jugada: se le devuelve el motivo y se le deja elegir otra vez.
 *
 * @param previous la clave de la jugada frenada ({@code attack(rayo)}…)
 * @param feedback el motivo que dio la regla de Java y que se le devolvió al modelo; lo calcula el servidor, no lo manda el navegador
 * @param result   lo que decidió esta vez, con el mismo formato que la primera decisión
 */
public record ReactionRetry(String previous, String feedback, ReactionFinish result) {
}
