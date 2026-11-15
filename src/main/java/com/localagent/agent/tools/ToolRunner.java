package com.localagent.agent.tools;

import com.localagent.agent.service.AgentTracePort;
import com.localagent.common.model.DomainException;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Ejecuta el caso de uso detrás de una tool, deja rastro (qué se llamó, con qué argumentos y qué se devolvió) y convierte errores
 * de negocio en un mensaje que el modelo pueda leer (en lugar de romper toda la conversación).
 */
@Component
public class ToolRunner {

    private final AgentTracePort trace;

    public ToolRunner(AgentTracePort trace) {
        this.trace = trace;
    }

    /** @param write true si la herramienta modifica datos; permite deducir la intención sin preguntarle al modelo */
    public Object run(String tool, boolean write, Supplier<Object> action) {
        return run(tool, write, Map.of(), action);
    }

    /** Igual, y además guarda los argumentos que mandó el modelo. */
    public Object run(String tool, boolean write, Map<String, Object> arguments, Supplier<Object> action) {
        try {
            Object result = action.get();
            trace.toolExecuted(tool, result, write);
            trace.toolDetail(tool, arguments, result, false);
            return result;
        } catch (DomainException | IllegalArgumentException e) {
            trace.toolFailed(tool, e.getMessage(), write);
            Map<String, String> error = Map.of("error", e.getMessage());
            trace.toolDetail(tool, arguments, error, true);
            return error;
        }
    }
}
