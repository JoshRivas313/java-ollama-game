package com.localagent.application.port.in;

import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.ProgressListener;
import com.localagent.application.dto.AgentResult;
import com.localagent.application.dto.ModelStatus;

public interface AskAgentUseCase {

    default AgentResult ask(String message, AgentOptions options) {
        return ask(message, options, ProgressListener.NONE);
    }

    /** Igual que {@link #ask(String, AgentOptions)}, avisando a {@code listener} de cada avance mientras ocurre. */
    AgentResult ask(String message, AgentOptions options, ProgressListener listener);

    ModelStatus status();
}
