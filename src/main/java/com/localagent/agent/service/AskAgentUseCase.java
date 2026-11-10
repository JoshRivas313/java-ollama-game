package com.localagent.agent.service;

import com.localagent.agent.service.AgentOptions;
import com.localagent.agent.service.ProgressListener;
import com.localagent.agent.service.AgentResult;
import com.localagent.agent.service.ModelStatus;

public interface AskAgentUseCase {

    default AgentResult ask(String message, AgentOptions options) {
        return ask(message, options, ProgressListener.NONE);
    }

    /** Igual que {@link #ask(String, AgentOptions)}, avisando a {@code listener} de cada avance mientras ocurre. */
    AgentResult ask(String message, AgentOptions options, ProgressListener listener);

    ModelStatus status();
}
