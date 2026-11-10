package com.localagent.agent.service;

import com.localagent.agent.service.AgentIntent;
import com.localagent.agent.service.AgentOptions;
import com.localagent.agent.service.ModelReply;
import com.localagent.agent.service.ModelStatus;

public interface AiModelPort {

    /** Envía el mensaje al modelo; el modelo puede invocar tools durante la llamada. Devuelve su texto sin reescribir. */
    ModelReply ask(String message, AgentOptions options);

    /**
     * Clasifica una petición cuando no hay herramientas usadas de las que deducir la intención.
     * Devuelve null si el modelo no pudo clasificarla; nunca altera la respuesta que ve el usuario.
     */
    AgentIntent classify(String question, String answer, AgentOptions options);

    ModelStatus status();
}
