package com.localagent.receipt.service;

import com.localagent.agent.service.Stage;
import com.localagent.common.service.TokenUsage;

import java.util.List;

/**
 * Boleta leída y VERIFICADA por el servidor: cada línea con su importe recalculado y su producto del inventario (si lo hay),
 * la suma de las líneas frente al total declarado y los avisos de todo lo que no cuadra. Solo lee: nunca modifica datos.
 *
 * @param declaredTotal total que dice la boleta; null si el modelo no lo encontró
 * @param computedTotal suma de cantidad por precio de las líneas leídas
 * @param balanced      true si hay total declarado y coincide con la suma (con un margen de un centavo)
 * @param warnings      qué revisar; vacío si todo cuadra
 * @param tokens        tokens que consumió la lectura, medidos por el modelo; null si no los informó
 * @param stages        pasos del servidor con su duración
 */
public record ReceiptResult(List<Line> lines, Double declaredTotal, double computedTotal, boolean balanced,
                            List<String> warnings, String model, long executionTimeMs, TokenUsage tokens, List<Stage> stages) {

    /** @param match producto del inventario al que corresponde la línea; null si no coincide con ninguno */
    public record Line(String description, double quantity, double unitPrice, double lineTotal, Match match) {
    }

    public record Match(long productId, String productName) {
    }
}
