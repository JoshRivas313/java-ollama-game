package com.localagent.arena.controller;

import com.localagent.agent.service.EvaluateAgentService;
import com.localagent.agent.service.EvaluationListener;
import com.localagent.arena.dto.EvaluationBatch;
import com.localagent.arena.dto.EvaluationDetail;
import com.localagent.arena.dto.EvaluationLive;
import com.localagent.arena.dto.EvaluationRunRequest;
import com.localagent.arena.model.EvaluationNotFoundException;
import com.localagent.arena.service.EvaluationHistoryService;
import com.localagent.common.controller.SseRunner;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/** Las evaluaciones de modelos: consultar las guardadas solo lee SQLite (sin Ollama); «medir ahora» sí corre los modelos y guarda la nueva. */
@RestController
@RequestMapping("/api/arena/evaluations")
@Tag(name = "Evaluación de modelos", description = "Mediciones guardadas de e2b y e4b, con el detalle de cada repetición cuando se conservó")
public class EvaluationController {

    /** La clave de una medición es la hora local en que se guardó, p. ej. 2026-11-20T11:59:01.552. */
    static final String BATCH = "^\\d{4}-\\d{2}-\\d{2}T[0-9:.]{4,24}$";

    /** Una medición completa (70 corridas en esta laptop) tarda un buen rato: el tope es generoso, y si el cliente se va se interrumpe antes. */
    private static final long RUN_TIMEOUT_MS = 3_600_000;
    static final java.util.List<String> MODELS = java.util.List.of("gemma4:e2b", "gemma4:e4b");

    private final EvaluationHistoryService history;
    private final EvaluateAgentService evaluate;
    private final SseRunner sse;

    public EvaluationController(EvaluationHistoryService history, EvaluateAgentService evaluate, SseRunner sse) {
        this.history = history;
        this.evaluate = evaluate;
        this.sse = sse;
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

    @Operation(summary = "Medir ahora (SSE): corre la evaluación y la guarda con la fecha de hoy",
            description = "Corre los casos por defecto con gemma4:e2b y gemma4:e4b, `runs` veces cada uno (1 a 5), y va contando el avance. Con `scope: quick` mide solo "
                    + "3 situaciones clave (≈ 90 s) en vez de las 7; también se guarda. Eventos: "
                    + "`start` (de qué se compone: total, modelos y escenarios), `run` (una repetición terminó: veredicto, herramientas esperadas y usadas, "
                    + "tiempo y cuántas llevan hechas), y al final `result` (si quedó guardada y los totales por modelo) o `error`. Necesita Ollama y usa "
                    + "el turno del modelo en cada repetición. Solo puede haber una a la vez (429 si ya hay otra). Si el cliente se va, se detiene y NO "
                    + "guarda una medición a medias.")
    @PostMapping(value = "/run", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter run(@Valid @RequestBody(required = false) EvaluationRunRequest request) {
        int repeats = request == null ? 1 : request.repeats();
        var cases = request != null && request.quick() ? evaluate.quickCases() : null;   // null = los 7 casos por defecto
        return sse.run(RUN_TIMEOUT_MS, sink -> {
            var report = evaluate.evaluate(cases, MODELS, repeats, new EvaluationListener() {
                @Override
                public void started(java.util.List<String> models, java.util.List<String> cases, int runs, int total) {
                    sink.send("start", new EvaluationLive.Start(total, runs, models, cases));
                }

                @Override
                public void result(com.localagent.agent.dto.EvaluationReport.CaseResult result, int done, int total) {
                    sink.send("run", EvaluationLive.Run.of(result, done, total));
                }

                @Override
                public void finished(boolean saved, java.util.Map<String, com.localagent.agent.dto.EvaluationReport.ModelSummary> summary) {
                    sink.send("result", new EvaluationLive.Done(saved, summary));
                }
            });
            if (report == null) {
                throw new IllegalStateException("La evaluación no devolvió resultado");
            }
        });
    }
}
