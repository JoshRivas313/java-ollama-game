package com.localagent.arena.service;

import com.localagent.arena.dto.ActionResult;
import com.localagent.arena.dto.GemmaState;

/**
 * Lo que Gemma puede hacer en su turno. Cada método es una herramienta que ve el modelo: él elige cuál llamar y con qué;
 * las reglas (energía, turno, vida completa) las aplica la batalla, no el modelo.
 */
public interface GemmaActionsUseCase {

    /** Cómo va la batalla, desde el punto de vista de Gemma. No cambia nada. */
    GemmaState state();

    /** Ataca con «golpe» o «rayo». */
    ActionResult attack(String move);

    ActionResult heal();

    ActionResult guard();

    /** Usa un objeto de la mochila: «botiquin» o «batido». Gasta el turno. */
    ActionResult useItem(String item);
}
