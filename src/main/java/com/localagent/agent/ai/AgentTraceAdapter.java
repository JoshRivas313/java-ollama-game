package com.localagent.agent.ai;

import com.localagent.agent.service.AgentTrace;
import com.localagent.agent.service.Progress;
import com.localagent.agent.service.ProgressListener;
import com.localagent.agent.service.AgentTracePort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Registra las tools ejecutadas durante una consulta. Spring AI ejecuta las tools de forma
 * síncrona en el hilo que llama al modelo, por eso basta un ThreadLocal.
 */
@Component
public class AgentTraceAdapter implements AgentTracePort {

    private static final Logger log = LoggerFactory.getLogger(AgentTraceAdapter.class);

    private static final class State {
        final List<String> tools = new ArrayList<>();
        final Map<String, Object> results = new LinkedHashMap<>();
        final List<String> errors = new ArrayList<>();
        boolean attemptedWrite;
        final long startNanos = System.nanoTime();
        final List<AgentTrace.ToolCall> calls = new ArrayList<>();
        final List<com.localagent.agent.service.ToolDetail> details = new ArrayList<>();
        final ProgressListener listener;

        State(ProgressListener listener) {
            this.listener = listener;
        }

        void record(String tool, boolean failed) {
            long atMs = (System.nanoTime() - startNanos) / 1_000_000;
            calls.add(new AgentTrace.ToolCall(tool, atMs, failed));
            listener.on(new Progress("TOOL", tool, failed, atMs));
        }
    }

    private final ThreadLocal<State> current = new ThreadLocal<>();

    @Override
    public void begin() {
        begin(ProgressListener.NONE);
    }

    @Override
    public void begin(ProgressListener listener) {
        current.set(new State(listener));
    }

    @Override
    public void toolExecuted(String tool, Object result, boolean write) {
        log.info("Tool ejecutada: {}", tool);
        State s = current.get();
        if (s != null) {
            s.tools.add(tool);
            s.results.put(tool, result);
            s.attemptedWrite |= write;
            s.record(tool, false);
        }
    }

    @Override
    public void toolFailed(String tool, String error, boolean write) {
        log.warn("Tool fallida: {} -> {}", tool, error);
        State s = current.get();
        if (s != null) {
            s.tools.add(tool);
            s.errors.add(tool + ": " + error);
            s.attemptedWrite |= write;
            s.record(tool, true);
        }
    }

    @Override
    public void toolDetail(String tool, java.util.Map<String, Object> arguments, Object result, boolean failed) {
        State s = current.get();
        if (s != null) {
            s.details.add(new com.localagent.agent.service.ToolDetail(tool, arguments == null ? java.util.Map.of() : arguments, result, failed,
                    (System.nanoTime() - s.startNanos) / 1_000_000));
        }
    }

    @Override
    public AgentTrace end() {
        State s = current.get();
        current.remove();
        if (s == null) {
            return new AgentTrace(List.of(), Map.of(), List.of(), false);
        }
        log.info("Consulta finalizada. Tools usadas: {}", s.tools);
        return new AgentTrace(List.copyOf(s.tools), new LinkedHashMap<>(s.results), List.copyOf(s.errors), s.attemptedWrite,
                List.copyOf(s.calls), List.copyOf(s.details));
    }
}
