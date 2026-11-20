package com.localagent.arena.dto;

import java.util.List;

/**
 * El resultado de la carrera de reacción.
 *
 * @param order     la orden que se gritó
 * @param situation la situación de la batalla (su nombre), o null si fue una orden libre
 * @param answer    lo correcto en esa situación, en pocas palabras, o null si no hay respuesta definida
 * @param fastest   el modelo que contestó antes, o null si solo uno pudo
 * @param interpretation el resumen completo: qué hizo cada uno, lo que dijo, quién fue primero, lo correcto y lo que enseña
 * @param headline  el resultado en una frase, para leerlo de un vistazo (qué hizo cada modelo con la orden y qué dijo el servidor)
 * @param lesson    lo que enseña la situación, o null si fue una orden libre
 */
public record ReactionReport(String order, String situation, String answer, List<ReactionFinish> results, String fastest, String interpretation,
                             String headline, String lesson) {
}
