package com.localagent.arena.service;

import java.util.List;
import com.localagent.arena.dto.ReactionReport;
import com.localagent.arena.dto.ReactionRetry;

public interface ReactionService {

    /**
     * Le grita una orden a dos modelos a la vez, en una situación fija de la batalla, y cuenta qué jugada elige cada uno, cuánto
     * tarda, si obedeció y si el servidor la aceptó. No toca la batalla en curso: cada modelo juega en una copia propia.
     *
     * @param order     lo que se les grita (puede ser null si {@code situation} trae su propia orden)
     * @param situation clave de una {@link DuelSituation}, o null para una orden libre (se juega con todo lleno)
     */
    ReactionReport run(String order, String situation, List<String> models, ReactionListener listener);

    /**
     * Le da otra oportunidad a un modelo cuya jugada frenó el servidor: se le devuelve el motivo (que calcula el servidor con sus reglas,
     * no el cliente) y elige otra vez en la misma situación. No toca la batalla en curso.
     *
     * @param previous la clave de la jugada que se frenó; si en realidad era válida, no hay nada que corregir y se rechaza
     */
    ReactionRetry retry(String order, String situation, String model, String previous);
}
