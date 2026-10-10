package com.localagent.application.port.out;

import com.localagent.application.dto.AgentTrace;
import com.localagent.application.dto.ProgressListener;

public interface AgentTracePort {

    void begin();

    /** Como {@link #begin()}, y además avisa a {@code listener} cada vez que termina una herramienta. */
    default void begin(ProgressListener listener) {
        begin();
    }

    /** @param write true si la herramienta modifica datos */
    void toolExecuted(String tool, Object result, boolean write);

    void toolFailed(String tool, String error, boolean write);

    AgentTrace end();
}
