package com.localagent.arena.service;

import java.util.List;
import com.localagent.arena.dto.DuelReport;
import com.localagent.arena.model.DuelSituation;

public interface DuelUseCase {

    List<DuelSituation> situations();

    /**
     * Pone a cada modelo en la misma situación, una ronda tras otra (una laptop atiende un modelo a la vez), y cuenta qué hizo cada
     * uno. La batalla en curso se guarda antes y se devuelve intacta al terminar.
     *
     * @param situation clave de una {@link DuelSituation}
     * @param rounds    de 1 a 5
     */
    DuelReport run(String situation, List<String> models, int rounds, DuelListener listener);
}
