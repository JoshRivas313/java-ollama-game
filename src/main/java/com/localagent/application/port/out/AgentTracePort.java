package com.localagent.application.port.out;

import com.localagent.application.dto.AgentTrace;

public interface AgentTracePort {

    void begin();

    void toolExecuted(String tool, Object result);

    void toolFailed(String tool, String error);

    AgentTrace end();
}
