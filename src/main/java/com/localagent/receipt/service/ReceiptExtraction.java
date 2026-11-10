package com.localagent.receipt.service;

import com.localagent.common.service.TokenUsage;

import java.util.List;

/**
 * Lo que el modelo leyó de una boleta, tal cual, sin comprobar. Es un dato no confiable: quien lo use debe verificarlo
 * (ver ReceiptVerifier) antes de mostrarlo como correcto.
 *
 * @param lines         las líneas de producto que el modelo encontró
 * @param declaredTotal el total que el modelo leyó en la boleta; null si no encontró ninguno
 * @param model         modelo que realmente hizo la lectura
 * @param usage         tokens que consumió la lectura; null si el modelo no los informó
 */
public record ReceiptExtraction(List<Line> lines, Double declaredTotal, String model, TokenUsage usage) {

    public ReceiptExtraction(List<Line> lines, Double declaredTotal, String model) {
        this(lines, declaredTotal, model, null);
    }

    /** Un campo null significa que el modelo no lo informó. */
    public record Line(String description, Double quantity, Double unitPrice) {
    }
}
