package com.localagent.agent.service.impl;

import com.localagent.common.service.ModelGate;
import com.localagent.common.service.ModelPolicy;
import com.localagent.common.model.TokenUsage;
import com.localagent.agent.dto.ModelStatus;
import com.localagent.agent.model.AgentDebug;
import com.localagent.agent.model.AgentIntent;
import com.localagent.agent.model.AgentOptions;
import com.localagent.agent.model.AgentResult;
import com.localagent.agent.model.AgentTrace;
import com.localagent.agent.model.Classification;
import com.localagent.agent.model.ModelReply;
import com.localagent.agent.model.Progress;
import com.localagent.agent.service.AgentTracePort;
import com.localagent.agent.service.AiModelPort;
import com.localagent.agent.service.AskAgentUseCase;
import com.localagent.agent.service.ProgressListener;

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
        Classification classified = hasText ? intentOf(message, text, recorded, opts) : null;
        AgentIntent intent = classified == null ? null : classified.intent();
        TokenUsage usage = total(reply.usage(), classified == null ? null : classified.usage());

        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        AgentDebug debug = new AgentDebug(reply.systemPrompt(), message, recorded.details(), hasText ? reply.text() : "");
        return new AgentResult(text, intent, reply.model(), reply.thinking(), recorded.toolsUsed(), elapsedMs,
                recorded.toolResults(), recorded.toolErrors(), recorded.calls(), usage, debug);
    }

    /**
     * Con herramientas usadas la intención se deduce de lo que pasó, sin otra llamada al modelo: ACTION si intentó
     * modificar datos y QUERY si solo leyó. Solo sin herramientas hace falta clasificar la pregunta.
     */
    private Classification intentOf(String question, String answer, AgentTrace recorded, AgentOptions opts) {
        if (!recorded.toolsUsed().isEmpty()) {
            return new Classification(recorded.attemptedWrite() ? AgentIntent.ACTION : AgentIntent.QUERY, null);
        }
        return model.classifyWithUsage(question, answer, opts);
    }

    /**
     * Suma los tokens de las dos llamadas al modelo (responder y clasificar). Si la respuesta no informó cifras no se
     * inventa un total; si solo faltan las de la clasificación, se conserva lo medido.
     */
    private static TokenUsage total(TokenUsage answer, TokenUsage classification) {
        if (answer == null || classification == null) {
            return answer;
        }
        return new TokenUsage(answer.promptTokens() + classification.promptTokens(),
                answer.completionTokens() + classification.completionTokens());
    }

    @Override
    public ModelStatus status() {
        return model.status();
    }
}
