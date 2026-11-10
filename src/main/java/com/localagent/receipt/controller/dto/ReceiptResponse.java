package com.localagent.receipt.controller.dto;

import com.localagent.agent.controller.dto.AgentResponse;
import com.localagent.common.controller.dto.UsageViews;

import com.localagent.common.service.CostEstimator;
import com.localagent.receipt.service.ReceiptResult;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Boleta leída por el modelo y verificada por el servidor. Solo lee: no modifica datos")
public record ReceiptResponse(
        List<Line> lines,
        @Schema(description = "Total que dice la boleta; null si el modelo no lo encontró") Double declaredTotal,
        @Schema(description = "Suma de cantidad por precio de las líneas leídas") double computedTotal,
        @Schema(description = "true si el total declarado coincide con la suma de las líneas") boolean balanced,
        @Schema(description = "Qué revisar; vacío si todo cuadra") List<String> warnings,
        String model,
        long executionTimeMs,
        @Schema(description = "Tokens que consumió la lectura, medidos por el modelo; null si no los informó")
        AgentResponse.Tokens tokens,
        @Schema(description = "Costo ESTIMADO con las tarifas configuradas (agent.pricing); null si no hay tarifas. Nunca es un cobro real")
        AgentResponse.Cost cost,
        @Schema(description = "Pasos del servidor y lo que tardó cada uno, en orden") List<UsageViews.StageView> stages) {

    @Schema(description = "match es el producto del inventario al que corresponde la línea; null si no coincide con ninguno")
    public record Line(String description, double quantity, double unitPrice, double lineTotal, Match match) {
    }

    public record Match(long productId, String productName) {
    }

    public static ReceiptResponse from(ReceiptResult r, CostEstimator costs) {
        return new ReceiptResponse(
                r.lines().stream().map(l -> new Line(l.description(), l.quantity(), l.unitPrice(), l.lineTotal(),
                        l.match() == null ? null : new Match(l.match().productId(), l.match().productName()))).toList(),
                r.declaredTotal(), r.computedTotal(), r.balanced(), r.warnings(), r.model(), r.executionTimeMs(), UsageViews.tokens(r.tokens()),
                UsageViews.cost(costs, r.tokens(), r.executionTimeMs()), UsageViews.stages(r.stages()));
    }
}
