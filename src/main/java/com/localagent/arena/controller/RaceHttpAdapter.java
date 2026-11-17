package com.localagent.arena.controller;

import com.localagent.arena.controller.dto.RaceRequest;
import com.localagent.arena.service.RaceFinish;
import com.localagent.arena.service.RaceListener;
import com.localagent.arena.service.RaceMode;
import com.localagent.arena.service.RaceReport;
import com.localagent.arena.service.RaceUpdate;
import com.localagent.arena.service.RaceUseCase;
import com.localagent.common.controller.GlobalExceptionHandler;
import com.localagent.common.controller.dto.ApiFailure;
import com.localagent.common.controller.dto.ErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
@Tag(name = "Carrera de modelos", description = "Los dos modelos dibujan a la vez al mismo personaje")
public class RaceHttpAdapter {

    private static final long STREAM_TIMEOUT_MS = 1_800_000;
    static final List<String> DEFAULT_MODELS = List.of("gemma4:e2b", "gemma4:e4b");

    private final RaceUseCase race;
    private final GlobalExceptionHandler errors;
    private final ExecutorService streams = Executors.newVirtualThreadPerTaskExecutor();

    public RaceHttpAdapter(RaceUseCase race, GlobalExceptionHandler errors) {
        this.race = race;
        this.errors = errors;
    }

    @Operation(summary = "Carrera de dibujo en directo (SSE)",
            description = "Los dos modelos dibujan a la vez al personaje descrito, en la misma CPU. Eventos: `start` (los modelos salen), "
                    + "`update` (lo dibujado hasta ahora por un modelo, con sus criterios), `finish` (un modelo terminó) y al final `result` "
                    + "(el informe con un ganador por criterio y una interpretación) o `error`. Usa el turno único del modelo: mientras dura "
                    + "nadie más puede usarlo.")
    @PostMapping(value = "/race/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@Valid @RequestBody RaceRequest request) {
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        List<String> models = request.models() == null || request.models().isEmpty() ? DEFAULT_MODELS : request.models();
        streams.execute(() -> {
            try {
                RaceReport report = race.run(request.prompt(), models, RaceMode.parse(request.mode()), new RaceListener() {
                    @Override
                    public void started(List<String> started) {
                        send(emitter, "start", new StartEvent(started));
                    }

                    @Override
                    public void update(RaceUpdate update) {
                        send(emitter, "update", update);
                    }

                    @Override
                    public void finish(RaceFinish finish) {
                        send(emitter, "finish", finish);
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

    public record StartEvent(List<String> models) {
    }

    private static void send(SseEmitter emitter, String name, Object data) {
        try {
            emitter.send(SseEmitter.event().name(name).data(data, MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException gone) {
            // conexión cerrada
        }
    }
}
