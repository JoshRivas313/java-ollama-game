package com.localagent.adapter.in.http.dto.response;

import com.localagent.application.dto.ReceiptResult;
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
        long executionTimeMs) {

    @Schema(description = "match es el producto del inventario al que corresponde la línea; null si no coincide con ninguno")
    public record Line(String description, double quantity, double unitPrice, double lineTotal, Match match) {
    }

    public record Match(long productId, String productName) {
    }

    public static ReceiptResponse from(ReceiptResult r) {
        return new ReceiptResponse(
                r.lines().stream().map(l -> new Line(l.description(), l.quantity(), l.unitPrice(), l.lineTotal(),
                        l.match() == null ? null : new Match(l.match().productId(), l.match().productName()))).toList(),
                r.declaredTotal(), r.computedTotal(), r.balanced(), r.warnings(), r.model(), r.executionTimeMs());
    }
}
