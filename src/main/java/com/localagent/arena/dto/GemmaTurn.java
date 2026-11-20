package com.localagent.arena.dto;

import com.localagent.agent.model.AgentResult;

/** El resultado del turno de Gemma: cómo quedó la batalla y qué hizo el agente. */
public record GemmaTurn(BattleView battle, AgentResult agent, boolean skipped) {
}
