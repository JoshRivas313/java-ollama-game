package com.localagent.application.usecase;

import com.localagent.application.config.ModelGate;
import com.localagent.application.config.ModelPolicy;
import com.localagent.application.dto.AgentIntent;
import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.AgentResult;
import com.localagent.application.dto.AgentTrace;
import com.localagent.application.dto.ModelReply;
import com.localagent.application.dto.Progress;
import com.localagent.application.dto.ProgressListener;
import com.localagent.application.dto.ModelStatus;
import com.localagent.application.port.in.AskAgentUseCase;
import com.localagent.application.port.out.AgentTracePort;
import com.localagent.application.port.out.AiModelPort;

public class AskAgentUseCaseImpl implements AskAgentUseCase {

    static final String NO_TEXT = "El modelo no devolvió texto.";

    private final AiModelPort model;
    private final AgentTracePort trace;
    private final ModelPolicy modelPolicy;
    private final ModelGate gate;

    public AskAgentUseCaseImpl(AiModelPort model, AgentTracePort trace, ModelPolicy modelPolicy, ModelGate gate) {
        this.model = model;
        this.trace = trace;
        this.modelPolicy = modelPolicy;
        this.gate = gate;
    }

    @Override
    public AgentResult ask(String message, AgentOptions options, ProgressListener listener) {
        AgentOptions opts = options == null ? AgentOptions.defaults() : options;
        modelPolicy.ensureAllowed(opts.model());   // antes de tocar al modelo
        // Un solo turno para toda la consulta (modelo y clasificación): el modelo local atiende una a la vez.
        return gate.run(() -> answer(message, opts, listener));
    }

    private AgentResult answer(String message, AgentOptions opts, ProgressListener listener) {
        long start = System.nanoTime();
        listener.on(new Progress("MODEL", null, false, 0));   // ya tiene el turno: el modelo empieza
        trace.begin(listener);
        ModelReply reply;
        AgentTrace recorded;
        try {
            reply = model.ask(message, opts);
        } finally {
            recorded = trace.end();
        }

        // El usuario ve siempre el texto real del modelo; la intención nunca lo reescribe.
        boolean hasText = reply.text() != null && !reply.text().isBlank();
        String text = hasText ? reply.text() : NO_TEXT;
        AgentIntent intent = hasText ? intentOf(message, text, recorded, opts) : null;

        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        return new AgentResult(text, intent, reply.model(), reply.thinking(), recorded.toolsUsed(), elapsedMs,
                recorded.toolResults(), recorded.toolErrors(), recorded.calls(), reply.usage());
    }

    /**
     * Con herramientas usadas la intención se deduce de lo que pasó, sin otra llamada al modelo: ACTION si intentó
     * modificar datos y QUERY si solo leyó. Solo sin herramientas hace falta clasificar la pregunta.
     */
    private AgentIntent intentOf(String question, String answer, AgentTrace recorded, AgentOptions opts) {
        if (!recorded.toolsUsed().isEmpty()) {
            return recorded.attemptedWrite() ? AgentIntent.ACTION : AgentIntent.QUERY;
        }
        return model.classify(question, answer, opts);
    }

    @Override
    public ModelStatus status() {
        return model.status();
    }
}
