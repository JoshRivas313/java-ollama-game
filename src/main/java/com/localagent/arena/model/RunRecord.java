package com.localagent.arena.model;

import java.util.List;

/**
 * Una repetición de una evaluación tal como se guardó: de qué medición es, qué escenario y modelo, qué herramientas debía usar y cuáles
 * usó, el veredicto, cuánto tardó y, si terminó mal, el error. {@code source} dice de dónde salió (la aplicación o una importación).
 */
public record RunRecord(String batch, String model, String caseName, int runIndex, List<String> expectedTools, List<String> actualTools,
                        String verdict, boolean correct, long durationMs, String error, String answer, String source) {

    /** Una corrida que terminó en error de ejecución: no es un acierto ni un fallo de criterio. */
    public boolean failed() {
        return "ERROR".equals(verdict);
    }
}
