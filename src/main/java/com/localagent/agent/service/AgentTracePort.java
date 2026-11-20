package com.localagent.agent.service;

import com.localagent.agent.model.AgentTrace;

public interface AgentTracePort {

    void begin();

    /** Como {@link #begin()}, y además avisa a {@code listener} cada vez que termina una herramienta. */
    default void begin(ProgressListener listener) {
        begin();
    }

    /** @param write true si la herramienta modifica datos */
    void toolExecuted(String tool, Object result, boolean write);

    void toolFailed(String tool, String error, boolean write);

    /** Los argumentos y el resultado de una llamada, para el inspector. Opcional: quien no los guarda no hace nada. */
    default void toolDetail(String tool, java.util.Map<String, Object> arguments, Object result, boolean failed) {
    }

    AgentTrace end();
}
