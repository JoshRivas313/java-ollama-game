package com.localagent.arena.service;

/**
 * Cómo terminó un modelo la carrera.
 *
 * @param ok     si entregó un dibujo utilizable; si no, {@code error} dice por qué
 * @param tokens tokens que informó el modelo (null si no los informó)
 * @param partial si el modelo no terminó bien el dibujo (no cerró el SVG o se cortó) y se muestra lo último que se pudo reconstruir
 */
public record RaceFinish(String model, boolean ok, String svg, String error, int shapes, int colors, int removed, int chunks,
                         long ms, Integer tokens, boolean partial) {
}
