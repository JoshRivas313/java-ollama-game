package com.localagent.arena.repository.impl;

import com.localagent.agent.dto.EvaluationReport.CaseResult;
import com.localagent.arena.repository.MeasurementJpaRepository;
import com.localagent.arena.repository.MeasurementRunJpaRepository;
import com.localagent.arena.repository.entity.MeasurementEntity;
import com.localagent.arena.repository.entity.MeasurementRunEntity;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Guarda una evaluación en SQLite: los agregados de siempre (tabla {@code measurements}) y el detalle de CADA repetición
 * ({@code measurement_runs}). Lo comparten la aplicación al evaluar y la importación de una evaluación ya hecha, para que las dos
 * calculen exactamente igual. No modifica ni borra nada de lo que ya hay: solo añade una medición nueva.
 */
@Component
public class MeasurementWriter {

    /** Procedencia de lo que guarda la propia aplicación al evaluar. */
    public static final String APPLICATION = "aplicación (evaluación de los casos por defecto)";
    static final int MAX_ANSWER = 2000;
    static final int MAX_ERROR = 400;

    private final MeasurementJpaRepository measurements;
    private final MeasurementRunJpaRepository runs;

    public MeasurementWriter(MeasurementJpaRepository measurements, MeasurementRunJpaRepository runs) {
        this.measurements = measurements;
        this.runs = runs;
    }

    /** @return la clave de la medición guardada */
    @Transactional
    public String write(LocalDateTime at, String source, List<CaseResult> results) {
        String batch = at.toString();
        // Las repeticiones se llaman «caso#2», «caso#3»…: se agrupan bajo el nombre base.
        Map<String, List<CaseResult>> groups = new LinkedHashMap<>();
        for (CaseResult r : results) {
            if (r.model() == null || "ERROR".equals(r.verdict())) {
                continue;   // un error del modelo no es una medición de criterio: no entra en los agregados (sí en el detalle)
            }
            groups.computeIfAbsent(r.model() + "::" + baseName(r.caseName()), k -> new ArrayList<>()).add(r);
        }
        groups.forEach((key, list) -> {
            CaseResult first = list.get(0);
            int correct = (int) list.stream().filter(CaseResult::correct).count();
            long avg = list.stream().mapToLong(CaseResult::executionTimeMs).sum() / list.size();
            measurements.save(new MeasurementEntity(batch, at, first.model(), baseName(first.caseName()), list.size(), correct, (int) avg));
        });
        for (CaseResult r : results) {
            if (r.model() == null) {
                continue;
            }
            runs.save(new MeasurementRunEntity(batch, r.model(), baseName(r.caseName()), runIndex(r.caseName()),
                    String.join(",", r.expectedTools() == null ? List.of() : r.expectedTools()),
                    String.join(",", r.actualTools() == null ? List.of() : r.actualTools()),
                    r.verdict(), r.correct(), (int) r.executionTimeMs(), cut(r.error(), MAX_ERROR), cut(r.message(), MAX_ANSWER), source));
        }
        return batch;
    }

    static String baseName(String caseName) {
        return caseName.split("#")[0];
    }

    static int runIndex(String caseName) {
        int i = caseName.indexOf('#');
        return i < 0 ? 1 : Integer.parseInt(caseName.substring(i + 1));
    }

    private static String cut(String text, int max) {
        return text == null || text.length() <= max ? text : text.substring(0, max);
    }
}
