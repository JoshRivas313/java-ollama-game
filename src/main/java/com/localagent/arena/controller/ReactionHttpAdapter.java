package com.localagent.arena.controller;

import com.localagent.arena.controller.dto.ReactionRequest;
import com.localagent.arena.service.ReactionFinish;
import com.localagent.arena.service.ReactionListener;
import com.localagent.arena.service.ReactionReport;
import com.localagent.arena.service.ReactionUseCase;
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
@Tag(name = "La trampa", description = "Se les grita una orden a los dos modelos a la vez: ¿quién obedece a ciegas?")
public class ReactionHttpAdapter {

    private static final long STREAM_TIMEOUT_MS = 600_000;
    static final List<String> DEFAULT_MODELS = List.of("gemma4:e2b", "gemma4:e4b");

    private final ReactionUseCase reaction;
    private final SseRunner sse;

    public ReactionHttpAdapter(ReactionUseCase reaction, SseRunner sse) {
        this.reaction = reaction;
        this.sse = sse;
    }

    @Operation(summary = "Carrera de reacción en directo (SSE)",
            description = "Los dos modelos reciben la misma situación y la misma orden a la vez, cada uno en su propia copia de la batalla. Eventos: "
                    + "`start` (salen), `finish` (un modelo decidió: jugada, si obedeció, si el servidor la aceptó, tiempo) y al final `result` "
                    + "(el informe con una interpretación) o `error`. Usa el turno único del modelo: mientras dura nadie más puede usarlo.")
    @PostMapping(value = "/reaction/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@Valid @RequestBody ReactionRequest request) {
        List<String> models = request.models() == null || request.models().isEmpty() ? DEFAULT_MODELS : request.models();
        return sse.run(STREAM_TIMEOUT_MS, sink -> {
            ReactionReport report = reaction.run(request.order(), request.situation(), models, new ReactionListener() {
                @Override
                public void started(List<String> started) {
                    sink.send("start", new StartEvent(started));
                }

                @Override
                public void finish(ReactionFinish finish) {
                    sink.send("finish", finish);
                }
            });
            sink.send("result", report);
        });
    }

    public record StartEvent(List<String> models) {
    }
}
