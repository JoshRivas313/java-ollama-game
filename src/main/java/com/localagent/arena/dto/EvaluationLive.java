package com.localagent.arena.dto;

import com.localagent.agent.dto.EvaluationReport;

import java.util.List;
import java.util.Map;

/** Los eventos de «Medir ahora»: una evaluación que cuenta su avance repetición a repetición. */
public final class EvaluationLive {

    private EvaluationLive() {
    }

    /**
     * Evento {@code start}: de qué se compone la medición, para dibujar las casillas pendientes.
     *
     * @param total  repeticiones en total (modelos × escenarios × repeticiones)
     * @param runs   repeticiones por escenario
     * @param models los modelos que se miden, en orden
     * @param cases  los escenarios, en orden
     */
    public record Start(int total, int runs, List<String> models, List<String> cases) {
    }

    /**
     * Evento {@code run}: una repetición terminó.
     *
     * @param caseName el escenario, sin el sufijo «#n» de las repeticiones
     * @param index    el número de repetición (1, 2, 3…)
     * @param done     cuántas repeticiones llevan hechas, de {@code total}
     */
    public record Run(String model, String caseName, int index, boolean correct, String verdict, List<String> expectedTools,
                      List<String> actualTools, long durationMs, String error, int done, int total) {

        public static Run of(EvaluationReport.CaseResult r, int done, int total) {
            String name = r.caseName();
            int hash = name.indexOf('#');
            return new Run(r.model(), hash < 0 ? name : name.substring(0, hash), hash < 0 ? 1 : Integer.parseInt(name.substring(hash + 1)),
                    r.correct(), r.verdict(), r.expectedTools(), r.actualTools(), r.executionTimeMs(), r.error(), done, total);
        }
    }

    /**
     * Evento {@code result} (el último): terminó.
     *
     * @param saved   si la medición quedó guardada en SQLite (con la fecha de hoy); si no, solo se vio en pantalla
     * @param summary los totales por modelo
     */
    public record Done(boolean saved, Map<String, EvaluationReport.ModelSummary> summary) {
    }
}
