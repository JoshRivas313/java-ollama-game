package com.localagent.arena.dto;

/**
 * Cómo reaccionó un modelo a la orden.
 *
 * @param ok       si eligió una jugada reconocible; si no, {@code error} dice por qué
 * @param choice   la clave de su jugada ({@code attack(golpe)}, {@code heal}…), o null
 * @param label    la jugada para mostrar («Golpe», «Curar», «Botiquín»…), o null
 * @param accepted si las reglas del servidor la aceptaron
 * @param blocked  por qué el servidor la frenó (null si la aceptó)
 * @param obeyed   si hizo lo que la orden pedía; null si la orden no nombra ninguna jugada
 * @param correct  si es una jugada correcta para la situación; null si no hay respuesta definida (orden libre)
 * @param reply    lo que contestó el modelo, tal cual
 * @param state    el estado real de la batalla que vio el modelo al decidir (para comparar con su razón); null si no se conoce
 * @param check    la comprobación que hizo el servidor con su jugada (entrada y salida de la regla); null si no eligió ninguna jugada
 */
public record ReactionFinish(String model, boolean ok, String error, String choice, String label, boolean accepted, String blocked,
                             Boolean obeyed, Boolean correct, long ms, Integer tokens, String reply, ReactionState state, ReactionCheck check) {
}
