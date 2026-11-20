package com.localagent.agent.service;

import com.localagent.agent.dto.ModelStatus;
import com.localagent.agent.model.AgentIntent;
import com.localagent.agent.model.AgentOptions;
import com.localagent.agent.model.Classification;
import com.localagent.agent.model.ModelReply;

public interface AiModelPort {

    /** Envía el mensaje al modelo; el modelo puede invocar tools durante la llamada. Devuelve su texto sin reescribir. */
    ModelReply ask(String message, AgentOptions options);

    /**
     * Clasifica una petición cuando no hay herramientas usadas de las que deducir la intención.
     * Devuelve null si el modelo no pudo clasificarla; nunca altera la respuesta que ve el usuario.
     */
    AgentIntent classify(String question, String answer, AgentOptions options);

    /**
     * Igual que {@link #classify} pero también informa los tokens que costó la clasificación, para que el consumo de la
     * consulta incluya las dos llamadas al modelo. Por defecto no los conoce (usage null).
     */
    default Classification classifyWithUsage(String question, String answer, AgentOptions options) {
        return new Classification(classify(question, answer, options), null);
    }

    ModelStatus status();
}
