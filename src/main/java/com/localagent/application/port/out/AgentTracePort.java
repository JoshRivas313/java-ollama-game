package com.localagent.application.port.out;

import com.localagent.application.dto.AgentTrace;

public interface AgentTracePort {

    void begin();

    /** @param write true si la herramienta modifica datos */
    void toolExecuted(String tool, Object result, boolean write);

    void toolFailed(String tool, String error, boolean write);

    AgentTrace end();
}
