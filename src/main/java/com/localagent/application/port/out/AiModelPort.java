package com.localagent.application.port.out;

import com.localagent.application.dto.AgentIntent;
import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.ModelReply;
import com.localagent.application.dto.ModelStatus;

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
