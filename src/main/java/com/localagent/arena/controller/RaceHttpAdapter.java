package com.localagent.arena.controller;

import com.localagent.arena.controller.dto.RaceRequest;
import com.localagent.arena.service.RaceFinish;
import com.localagent.arena.service.RaceListener;
import com.localagent.arena.service.RaceMode;
import com.localagent.arena.service.RaceReport;
import com.localagent.arena.service.RaceUpdate;
import com.localagent.arena.service.RaceUseCase;
import com.localagent.common.controller.SseRunner;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

@RestController
@RequestMapping("/api/arena")
@Tag(name = "Carrera de modelos", description = "Los dos modelos dibujan a la vez al mismo personaje")
public class RaceHttpAdapter {

    private static final long STREAM_TIMEOUT_MS = 1_800_000;
    static final List<String> DEFAULT_MODELS = List.of("gemma4:e2b", "gemma4:e4b");

    private final RaceUseCase race;
    private final SseRunner sse;

    public RaceHttpAdapter(RaceUseCase race, SseRunner sse) {
        this.race = race;
        this.sse = sse;
    }

    @Operation(summary = "Carrera de dibujo en directo (SSE)",
            description = "Los dos modelos dibujan a la vez al personaje descrito, en la misma CPU. Eventos: `start` (los modelos salen), "
                    + "`update` (lo dibujado hasta ahora por un modelo, con sus criterios), `finish` (un modelo terminó) y al final `result` "
                    + "(el informe con un ganador por criterio y una interpretación) o `error`. Usa el turno único del modelo: mientras dura "
                    + "nadie más puede usarlo.")
    @PostMapping(value = "/race/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@Valid @RequestBody RaceRequest request) {
        List<String> models = request.models() == null || request.models().isEmpty() ? DEFAULT_MODELS : request.models();
        return sse.run(STREAM_TIMEOUT_MS, sink -> {
            RaceReport report = race.run(request.prompt(), models, RaceMode.parse(request.mode()), new RaceListener() {
                @Override
                public void started(List<String> started) {
                    sink.send("start", new StartEvent(started));
                }

                @Override
                public void update(RaceUpdate update) {
                    sink.send("update", update);
                }

                @Override
                public void finish(RaceFinish finish) {
                    sink.send("finish", finish);
                }
            });
            sink.send("result", report);
        });
    }

    public record StartEvent(List<String> models) {
    }
}
