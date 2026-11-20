package com.localagent.arena.service;

import com.localagent.agent.model.AgentOptions;
import com.localagent.agent.service.ProgressListener;
import com.localagent.arena.dto.GemmaTurn;

public interface GemmaTurnUseCase {

    /**
     * Le da el turno a Gemma: el agente consulta la batalla y elige una jugada con sus herramientas. Si no consigue hacer
     * ninguna jugada válida, pierde el turno y la batalla sigue (nunca se queda atascada).
     *
     * @param hint lo que la persona le dice a Gemma (puede ser null); es una sugerencia, no una orden
     */
    GemmaTurn play(String hint, AgentOptions options, ProgressListener listener);
}
