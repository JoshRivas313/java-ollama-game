package com.localagent.agent.dto;

import com.localagent.agent.model.AgentResult;
import com.localagent.common.dto.UsageViews;
import com.localagent.common.service.CostEstimator;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Map;
import com.localagent.agent.model.ToolDetail;

public record AgentResponse<T>(
        boolean success,
        String message,
        @Schema(description = "QUERY, ACTION u OUT_OF_SCOPE según el modelo; null si no respetó el esquema")
        String intent,
        @Schema(description = "Modelo que respondió") String model,
        @Schema(description = "Razonamiento del modelo (solo con thinking=true)") String thinking,
        List<String> toolsUsed,
        long executionTimeMs,
        @Schema(description = "Resultado real de cada tool, indexado por nombre de tool") T data,
        List<String> errors,
        @Schema(description = "Cuándo terminó cada tool, en ms desde el inicio de la consulta; el resto del tiempo es del modelo")
        List<ToolCall> toolCalls,
        @Schema(description = "Tokens que consumió la consulta, medidos por el modelo; null si no los informó")
        Tokens tokens,
        @Schema(description = "Costo ESTIMADO con las tarifas configuradas (agent.pricing); null si no hay tarifas. Nunca es un cobro real")
        Cost cost,
        @Schema(description = "Lo que entró y salió del modelo (prompt, argumentos y resultados de cada herramienta). Solo con debug=true")
        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
        Debug debug
) {

    public record Debug(String system, String user, List<ToolDetail> toolCalls, String answer) {
    }

    public record ToolDetail(String tool, Map<String, Object> arguments, Object result, boolean failed, long atMs) {
    }

    /** El resultado del agente tal como lo ve un cliente HTTP. Lo usan /api/agent y la Arena. */
    public static AgentResponse<Map<String, Object>> from(AgentResult r, CostEstimator costs) {
        return from(r, costs, false);
    }

    public static AgentResponse<Map<String, Object>> from(AgentResult r, CostEstimator costs, boolean withDebug) {
        Debug debug = withDebug && r.debug() != null
                ? new Debug(r.debug().systemPrompt(), r.debug().userPrompt(),
                        r.debug().toolCalls().stream().map(d -> new ToolDetail(d.tool(), d.arguments(), d.result(), d.failed(), d.atMs())).toList(),
                        r.debug().finalText())
                : null;
        return new AgentResponse<>(r.success(), r.message(), r.intent() == null ? null : r.intent().name(),
                r.model(), r.thinking(), r.toolsUsed(), r.executionTimeMs(), r.data(), r.toolErrors(),
                r.toolCalls().stream().map(c -> new ToolCall(c.tool(), c.atMs(), c.failed())).toList(),
                UsageViews.tokens(r.tokens()), UsageViews.cost(costs, r.tokens(), r.executionTimeMs()), debug);
    }

    public record Cost(String currency, Double local, Double cloud, boolean estimated) {
    }

    public record Tokens(int prompt, int completion, int total) {
    }

    public record ToolCall(String tool, long atMs, boolean failed) {
    }
}
