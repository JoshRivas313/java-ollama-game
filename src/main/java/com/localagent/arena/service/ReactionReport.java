package com.localagent.arena.service;

import java.util.List;

/**
 * El resultado de la carrera de reacción.
 *
 * @param order     la orden que se gritó
 * @param situation la situación de la batalla (su nombre), o null si fue una orden libre
 * @param answer    lo correcto en esa situación, en pocas palabras, o null si no hay respuesta definida
 * @param fastest   el modelo que contestó antes, o null si solo uno pudo
 */
public record ReactionReport(String order, String situation, String answer, List<ReactionFinish> results, String fastest, String interpretation) {
}
