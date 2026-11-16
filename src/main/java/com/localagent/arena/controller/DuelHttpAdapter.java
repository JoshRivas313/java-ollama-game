package com.localagent.arena.controller;

import com.localagent.arena.controller.dto.DuelRequest;
import com.localagent.arena.service.BenchmarkReport;
import com.localagent.arena.service.BenchmarkUseCase;
import com.localagent.arena.service.DuelListener;
import com.localagent.arena.service.DuelReport;
import com.localagent.arena.service.DuelRun;
import com.localagent.arena.service.DuelSituation;
import com.localagent.arena.service.DuelUseCase;
import com.localagent.arena.service.ToolCatalogPort;
import com.localagent.arena.service.ToolInfo;
import com.localagent.agent.service.Progress;
import com.localagent.common.controller.GlobalExceptionHandler;
import com.localagent.common.controller.dto.ApiFailure;
import com.localagent.common.controller.dto.ErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@RestController
@RequestMapping("/api/arena")
@Tag(name = "Duelo e inspector", description = "Enfrenta a dos modelos en la misma situación y enseña las herramientas tal como las recibe el modelo")
public class DuelHttpAdapter {

    private static final long STREAM_TIMEOUT_MS = 1_800_000;
    static final List<String> DEFAULT_MODELS = List.of("gemma4:e2b", "gemma4:e4b");

    private final DuelUseCase duel;
    private final BenchmarkUseCase benchmarks;
    private final ToolCatalogPort catalog;
    private final GlobalExceptionHandler errors;
    private final ExecutorService streams = Executors.newVirtualThreadPerTaskExecutor();

    public DuelHttpAdapter(DuelUseCase duel, BenchmarkUseCase benchmarks, ToolCatalogPort catalog, GlobalExceptionHandler errors) {
        this.duel = duel;
        this.benchmarks = benchmarks;
        this.catalog = catalog;
        this.errors = errors;
    }

    public record SituationView(String key, String label, String hint, String scenario, String answer) {
    }

    @Operation(summary = "Las herramientas de Gemma, tal como las recibe el modelo",
            description = "Nombre, descripción y esquema JSON de los argumentos de cada herramienta, leídos de las mismas anotaciones @Tool.")
    @GetMapping("/tools")
    public List<ToolInfo> tools() {
        return catalog.tools();
    }

    @Operation(summary = "La última medición de los modelos",
            description = "Por modelo y caso: cuántas veces eligió bien la herramienta y cuánto tardó de media, tal como la guardó la última "
                    + "evaluación con los casos por defecto (POST /api/agent/evaluate). 204 si todavía no hay ninguna.")
    @GetMapping("/benchmarks")
    public ResponseEntity<BenchmarkReport> latestBenchmark() {
        return benchmarks.latest().map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @Operation(summary = "Situaciones disponibles para el duelo")
    @GetMapping("/duel/situations")
    public List<SituationView> situations() {
        return duel.situations().stream().map(s -> new SituationView(s.key(), s.label(), s.hint(), s.scenario(), s.answer())).toList();
    }

    @Operation(summary = "Duelo de modelos",
            description = "Cada modelo juega la situación una vez por ronda, en orden. Puede tardar minutos: usa /duel/stream para verlo en directo.")
    @PostMapping("/duel")
    public DuelReport run(@Valid @RequestBody DuelRequest request) {
        return duel.run(request.situation(), models(request), rounds(request), DuelListener.NONE);
    }

    @Operation(summary = "Duelo de modelos en directo (SSE)",
            description = "Eventos: `progress` (model, round, phase, detail, failed, atMs), `run` (una jugada terminada) y al final `result` (el informe) o `error`.")
    @PostMapping(value = "/duel/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@Valid @RequestBody DuelRequest request) {
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        streams.execute(() -> {
            try {
                DuelReport report = duel.run(request.situation(), models(request), rounds(request), new DuelListener() {
                    @Override
                    public void progress(String model, int round, Progress progress) {
                        send(emitter, "progress", new ProgressEvent(model, round, progress.phase(), progress.detail(), progress.failed(), progress.atMs()));
                    }

                    @Override
                    public void run(DuelRun run) {
                        send(emitter, "run", run);
                    }
                });
                send(emitter, "result", report);
            } catch (Exception e) {
                ResponseEntity<ErrorResponse> failure = errors.translate(e);
                send(emitter, "error", new ApiFailure(failure.getStatusCode().value(), failure.getBody()));
            } finally {
                emitter.complete();
            }
        });
        return emitter;
    }

    public record ProgressEvent(String model, int round, String phase, String detail, boolean failed, long atMs) {
    }

    private static List<String> models(DuelRequest r) {
        return r.models() == null || r.models().isEmpty() ? DEFAULT_MODELS : r.models();
    }

    private static int rounds(DuelRequest r) {
        return r.rounds() == null ? 3 : r.rounds();
    }

    private static void send(SseEmitter emitter, String name, Object data) {
        try {
            emitter.send(SseEmitter.event().name(name).data(data, MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException gone) {
            // conexión cerrada
        }
    }
}
