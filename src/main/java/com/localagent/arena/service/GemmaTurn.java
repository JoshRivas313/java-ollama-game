package com.localagent.arena.service;

import com.localagent.agent.service.AgentResult;

/** El resultado del turno de Gemma: cómo quedó la batalla y qué hizo el agente. */
public record GemmaTurn(BattleView battle, AgentResult agent, boolean skipped) {
}
