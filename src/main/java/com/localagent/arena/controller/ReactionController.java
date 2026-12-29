package com.localagent.arena.controller;

import com.localagent.arena.dto.ReactionRequest;
import com.localagent.arena.dto.ReactionRetry;
import com.localagent.arena.dto.ReactionRetryRequest;
import com.localagent.arena.dto.ReactionFinish;
import com.localagent.arena.service.ReactionListener;
import com.localagent.arena.dto.ReactionReport;
import com.localagent.arena.service.ReactionService;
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
public class ReactionController {

    private static final long STREAM_TIMEOUT_MS = 600_000;
    static final List<String> DEFAULT_MODELS = List.of("gemma4:e2b", "gemma4:e4b");

    private final ReactionService reaction;
    private final SseRunner sse;

    public ReactionController(ReactionService reaction, SseRunner sse) {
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

    @Operation(summary = "Dale otra oportunidad a un modelo al que el servidor le frenó la jugada",
            description = "Se le devuelve el motivo (que calcula el servidor con sus reglas sobre la misma situación; el navegador solo manda la clave de la "
                    + "jugada) y el modelo elige otra vez. Responde con la jugada frenada, el motivo devuelto y la nueva decisión. Rechaza (400) una jugada "
                    + "que en realidad era válida. Usa el turno único del modelo (429 si está ocupado).")
    @PostMapping("/reaction/retry")
    public ReactionRetry retry(@Valid @RequestBody ReactionRetryRequest request) {
        return reaction.retry(request.order(), request.situation(), request.model(), request.previous());
    }

    public record StartEvent(List<String> models) {
    }
}
