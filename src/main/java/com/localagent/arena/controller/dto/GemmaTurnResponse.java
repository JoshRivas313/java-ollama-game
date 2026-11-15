package com.localagent.arena.controller.dto;

import com.localagent.agent.controller.dto.AgentResponse;
import com.localagent.arena.service.BattleView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Map;

public record GemmaTurnResponse(
        @Schema(description = "Cómo quedó la batalla después del turno de Gemma") BattleView battle,
        @Schema(description = "true si Gemma no logró hacer ninguna jugada válida y perdió el turno") boolean skipped,
        @Schema(description = "Lo que hizo el agente: herramientas usadas, razonamiento, tiempos y tokens")
        AgentResponse<Map<String, Object>> agent) {
}
