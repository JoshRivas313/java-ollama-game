package com.localagent.agent.service;

import com.localagent.agent.dto.ModelStatus;
import com.localagent.agent.model.AgentOptions;
import com.localagent.agent.model.AgentResult;

public interface AskAgentUseCase {

    default AgentResult ask(String message, AgentOptions options) {
        return ask(message, options, ProgressListener.NONE);
    }

    /** Igual que {@link #ask(String, AgentOptions)}, avisando a {@code listener} de cada avance mientras ocurre. */
    AgentResult ask(String message, AgentOptions options, ProgressListener listener);

    ModelStatus status();
}
