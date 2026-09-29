package com.localagent.application.port.out;

import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.ModelReply;
import com.localagent.application.dto.ModelStatus;

public interface AiModelPort {

    /** Envía el mensaje al modelo; el modelo puede invocar tools durante la llamada. */
    ModelReply ask(String message, AgentOptions options);

    ModelStatus status();
}
