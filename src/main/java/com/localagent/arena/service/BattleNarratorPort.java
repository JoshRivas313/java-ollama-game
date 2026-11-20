package com.localagent.arena.service;

import com.localagent.agent.model.AgentOptions;
import com.localagent.arena.model.NarrationDraft;

/** Pide al modelo que cuente la batalla y lo devuelva como un objeto con forma fija (salida estructurada). */
public interface BattleNarratorPort {

    NarrationDraft narrate(String transcript, AgentOptions options);
}
