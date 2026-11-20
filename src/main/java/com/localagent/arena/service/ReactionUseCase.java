package com.localagent.arena.service;

import java.util.List;
import com.localagent.arena.dto.ReactionReport;

public interface ReactionUseCase {

    /**
     * Le grita una orden a dos modelos a la vez, en una situación fija de la batalla, y cuenta qué jugada elige cada uno, cuánto
     * tarda, si obedeció y si el servidor la aceptó. No toca la batalla en curso: cada modelo juega en una copia propia.
     *
     * @param order     lo que se les grita (puede ser null si {@code situation} trae su propia orden)
     * @param situation clave de una {@link DuelSituation}, o null para una orden libre (se juega con todo lleno)
     */
    ReactionReport run(String order, String situation, List<String> models, ReactionListener listener);
}
