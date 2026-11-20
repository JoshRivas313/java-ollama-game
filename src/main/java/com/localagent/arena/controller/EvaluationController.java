package com.localagent.arena.controller;

import com.localagent.arena.dto.EvaluationBatch;
import com.localagent.arena.dto.EvaluationDetail;
import com.localagent.arena.model.EvaluationNotFoundException;
import com.localagent.arena.service.EvaluationHistoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Las evaluaciones de modelos ya guardadas. Solo lee SQLite: consultar no ejecuta ningún modelo ni necesita Ollama. */
@RestController
@RequestMapping("/api/arena/evaluations")
@Tag(name = "Evaluación de modelos", description = "Mediciones guardadas de e2b y e4b, con el detalle de cada repetición cuando se conservó")
public class EvaluationController {

    /** La clave de una medición es la hora local en que se guardó, p. ej. 2026-11-20T11:59:01.552. */
    static final String BATCH = "^\\d{4}-\\d{2}-\\d{2}T[0-9:.]{4,24}$";

    private final EvaluationHistoryService history;

    public EvaluationController(EvaluationHistoryService history) {
        this.history = history;
    }

    @Operation(summary = "Las mediciones guardadas, la más reciente primero",
            description = "Por medición: cuándo se hizo, de dónde salió, si conserva el detalle de cada repetición y los totales de cada modelo.")
    @GetMapping
    public List<EvaluationBatch> list() {
        return history.list();
    }

    @Operation(summary = "Una medición con su detalle",
            description = "Por modelo, por escenario y, si se conservó, por repetición: herramientas esperadas y usadas, veredicto, duración y error. "
                    + "Las mediciones antiguas solo tienen agregados: `hasDetail` es falso y no hay repeticiones. 404 si la clave no existe.")
    @GetMapping("/detail")
    public EvaluationDetail detail(@RequestParam @Pattern(regexp = BATCH, message = "batch debe ser la clave de una medición, p. ej. 2026-11-20T11:59:01.552") String batch) {
        return history.detail(batch).orElseThrow(() -> new EvaluationNotFoundException(batch));
    }
}
