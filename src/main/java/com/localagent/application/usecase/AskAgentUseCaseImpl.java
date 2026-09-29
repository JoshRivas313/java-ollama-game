package com.localagent.application.usecase;

import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.AgentResult;
import com.localagent.application.dto.AgentTrace;
import com.localagent.application.dto.ModelReply;
import com.localagent.application.dto.ModelStatus;
import com.localagent.application.port.in.AskAgentUseCase;
import com.localagent.application.port.out.AgentTracePort;
import com.localagent.application.port.out.AiModelPort;

public class AskAgentUseCaseImpl implements AskAgentUseCase {

    private final AiModelPort model;
    private final AgentTracePort trace;

    public AskAgentUseCaseImpl(AiModelPort model, AgentTracePort trace) {
        this.model = model;
        this.trace = trace;
    }

    @Override
    public AgentResult ask(String message, AgentOptions options) {
        long start = System.nanoTime();
        trace.begin();
        ModelReply reply;
        AgentTrace recorded;
        try {
            reply = model.ask(message, options == null ? AgentOptions.defaults() : options);
        } finally {
            recorded = trace.end();
        }
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        return new AgentResult(reply.answer().summary(), reply.answer().intent(), reply.model(), reply.thinking(),
                recorded.toolsUsed(), elapsedMs, recorded.toolResults(), recorded.toolErrors());
    }

    @Override
    public ModelStatus status() {
        return model.status();
    }
}
