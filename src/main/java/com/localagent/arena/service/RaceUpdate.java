package com.localagent.arena.service;

/**
 * El dibujo de un modelo en este momento de la carrera: el SVG ya reconstruido por el servidor y los criterios que se ven en vivo.
 *
 * @param svg     lo dibujado hasta ahora (seguro: pasó por el sanitizador)
 * @param shapes  formas dibujadas
 * @param colors  colores distintos usados
 * @param removed piezas que el servidor tuvo que descartar por no estar permitidas
 * @param chunks  trozos de texto recibidos (una medida aproximada de lo escrito)
 * @param ms      milisegundos desde la salida
 */
public record RaceUpdate(String model, String svg, int shapes, int colors, int removed, int chunks, long ms) {
}
