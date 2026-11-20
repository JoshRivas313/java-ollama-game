package com.localagent.arena.service;

import com.localagent.agent.model.AgentOptions;
import com.localagent.arena.dto.BattleSummary;

public interface BattleSummaryUseCase {

    /** Resume la batalla terminada con el modelo y contrasta lo que dice con lo ocurrido. */
    BattleSummary summarize(AgentOptions options);
}
