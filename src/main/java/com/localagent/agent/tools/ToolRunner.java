package com.localagent.agent.tools;

import com.localagent.agent.service.AgentTracePort;
import com.localagent.common.model.DomainException;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Ejecuta el caso de uso detrás de una tool, deja rastro y convierte errores de negocio en un
 * mensaje que el modelo pueda leer (en lugar de romper toda la conversación).
 */
@Component
public class ToolRunner {

    private final AgentTracePort trace;

    public ToolRunner(AgentTracePort trace) {
        this.trace = trace;
    }

    /** @param write true si la herramienta modifica datos; permite deducir la intención sin preguntarle al modelo */
    public Object run(String tool, boolean write, Supplier<Object> action) {
        try {
            Object result = action.get();
            trace.toolExecuted(tool, result, write);
            return result;
        } catch (DomainException | IllegalArgumentException e) {
            trace.toolFailed(tool, e.getMessage(), write);
            return Map.of("error", e.getMessage());
        }
    }
}
