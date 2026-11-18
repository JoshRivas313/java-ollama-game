package com.localagent.arena.service;

import com.localagent.agent.service.AgentOptions;
import com.localagent.agent.service.ModelReply;

import java.util.function.Consumer;

/** El modelo lee la situación de la batalla y la orden gritada, y contesta con su jugada en una línea. Sin herramientas: Java la valida. */
public interface ReactionPort {

    ModelReply decide(String system, String order, AgentOptions options, Consumer<String> onText);
}
