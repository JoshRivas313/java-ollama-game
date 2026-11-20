package com.localagent.arena.dto;

import java.util.List;

/**
 * Una medición guardada, en una línea: cuándo se hizo, de dónde salió y cómo le fue a cada modelo. {@code hasDetail} dice si se conserva
 * el resultado de cada repetición; las mediciones antiguas solo guardaron agregados por caso.
 *
 * @param batch      la clave de la medición (la hora local en que se guardó, ISO-8601)
 * @param measuredAt cuándo se midió (ISO-8601, hora local del servidor)
 * @param source     «aplicación», o de dónde se importó; null si es una medición antigua sin procedencia registrada
 */
public record EvaluationBatch(String batch, String measuredAt, boolean hasDetail, String source, List<ModelTotals> models) {

    /**
     * @param runs   corridas hechas (con detalle incluye las que terminaron en error)
     * @param errors corridas que terminaron en error de ejecución; no cuentan como acierto
     * @param avgMs  tiempo medio por corrida, sin contar las que terminaron en error
     */
    public record ModelTotals(String model, int correct, int runs, int errors, long avgMs) {
    }
}
