package com.localagent.application.port.in;

import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.AgentResult;
import com.localagent.application.dto.ModelStatus;

public interface AskAgentUseCase {

    AgentResult ask(String message, AgentOptions options);

    ModelStatus status();
}
