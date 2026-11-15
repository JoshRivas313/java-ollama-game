package com.localagent.arena.controller;

import com.localagent.agent.controller.dto.AgentResponse;
import com.localagent.agent.service.AgentOptions;
import com.localagent.arena.controller.dto.GemmaTurnRequest;
import com.localagent.arena.controller.dto.GemmaTurnResponse;
import com.localagent.arena.controller.dto.PlayerMoveRequest;
import com.localagent.arena.service.BattleSummary;
import com.localagent.arena.service.BattleSummaryUseCase;
import com.localagent.arena.service.BattleUseCase;
import com.localagent.arena.service.BattleView;
import com.localagent.arena.service.GemmaTurn;
import com.localagent.arena.service.GemmaTurnUseCase;
import com.localagent.arena.service.Scoreboard;
import com.localagent.common.controller.GlobalExceptionHandler;
import com.localagent.common.controller.dto.ApiFailure;
import com.localagent.common.controller.dto.ErrorResponse;
import com.localagent.common.service.CostEstimator;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@RestController
@RequestMapping("/api/arena")
@Tag(name = "Arena", description = "Una batalla por turnos contra Gemma: ella elige su jugada con herramientas Java")
public class ArenaHttpAdapter {

    /** El modelo local puede tardar minutos; coincide con el margen de lectura hacia Ollama. */
    private static final long STREAM_TIMEOUT_MS = 600_000;

    private final BattleUseCase battles;
    private final GemmaTurnUseCase gemmaTurn;
    private final BattleSummaryUseCase summaries;
    private final CostEstimator costs;
    private final GlobalExceptionHandler errors;
    // Un hilo por turno en curso; el turno único del modelo (ModelGate) ya limita cuántos trabajan a la vez.
    private final ExecutorService streams = Executors.newVirtualThreadPerTaskExecutor();

    public ArenaHttpAdapter(BattleUseCase battles, GemmaTurnUseCase gemmaTurn, BattleSummaryUseCase summaries,
                            CostEstimator costs, GlobalExceptionHandler errors) {
        this.battles = battles;
        this.gemmaTurn = gemmaTurn;
        this.summaries = summaries;
        this.costs = costs;
        this.errors = errors;
    }

    @Operation(summary = "Empezar una batalla nueva", description = "Vida completa para los dos; empieza la persona.")
    @PostMapping("/battles")
    @ResponseStatus(HttpStatus.CREATED)
    public BattleView start() {
        return battles.start();
    }

    @Operation(summary = "Cómo va la batalla en curso")
    @GetMapping("/battles/current")
    public BattleView current() {
        return battles.current();
    }

    @Operation(summary = "Jugar tu turno",
            description = "Si la jugada no es legal (sin energía, curar con la vida completa, fuera de turno) responde 422 y no cambia nada.")
    @PostMapping("/battles/current/player-move")
    public BattleView playerMove(@Valid @RequestBody PlayerMoveRequest request) {
        return battles.playerMove(request.move());
    }

    @Operation(summary = "Usar un objeto de tu mochila",
            description = "botiquin (+40 de vida) o batido (+25 de energía). Gasta tu turno. Si no se puede (sin objetos, vida completa, fuera de turno) responde 422 y no cambia nada.")
    @PostMapping("/battles/current/player-item")
    public BattleView playerItem(@Valid @RequestBody com.localagent.arena.controller.dto.PlayerItemRequest request) {
        return battles.playerItem(request.item());
    }

    @Operation(summary = "Turno de Gemma",
            description = "El agente consulta la batalla y elige una jugada con sus herramientas (getBattleState, attack, heal, guard). "
                    + "Si no logra una jugada válida, pierde el turno. Con un modelo local puede tardar de segundos a minutos.")
    @PostMapping("/battles/current/gemma-turn")
    public GemmaTurnResponse gemmaTurn(@Valid @RequestBody(required = false) GemmaTurnRequest request) {
        GemmaTurnRequest r = request == null ? new GemmaTurnRequest(null, null, null, null) : request;
        return toResponse(gemmaTurn.play(r.message(), options(r), com.localagent.agent.service.ProgressListener.NONE), Boolean.TRUE.equals(r.debug()));
    }

    @Operation(summary = "Turno de Gemma viendo el avance en directo (SSE)",
            description = "Mismo resultado que /gemma-turn, pero como flujo de eventos: `progress` cuando el modelo empieza y cada vez que "
                    + "termina una herramienta, y al final `result` (o `error`). Así se ve a Gemma decidir mientras piensa.")
    @PostMapping(value = "/battles/current/gemma-turn/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter gemmaTurnStream(@Valid @RequestBody(required = false) GemmaTurnRequest request) {
        GemmaTurnRequest r = request == null ? new GemmaTurnRequest(null, null, null, null) : request;
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        streams.execute(() -> {
            try {
                GemmaTurn turn = gemmaTurn.play(r.message(), options(r), progress -> send(emitter, "progress", progress));
                send(emitter, "result", toResponse(turn, Boolean.TRUE.equals(r.debug())));
            } catch (Exception e) {
                ResponseEntity<ErrorResponse> failure = errors.translate(e);
                send(emitter, "error", new ApiFailure(failure.getStatusCode().value(), failure.getBody()));
            } finally {
                emitter.complete();
            }
        });
        return emitter;
    }

    @Operation(summary = "Resumen de la batalla terminada (salida estructurada)",
            description = "Gemma cuenta la batalla y la respuesta llega como un objeto con campos. El ganador lo pone el servidor; "
                    + "`winnerVerified` dice si el modelo acertó.")
    @PostMapping("/battles/current/summary")
    public BattleSummary summary(@RequestParam(required = false) String model) {
        return summaries.summarize(new AgentOptions(model, false));
    }

    @Operation(summary = "Marcador de las batallas terminadas (SQLite)")
    @GetMapping("/scoreboard")
    public Scoreboard scoreboard() {
        return battles.scoreboard();
    }

    private static AgentOptions options(GemmaTurnRequest r) {
        return new AgentOptions(r.model(), Boolean.TRUE.equals(r.thinking()));
    }

    private GemmaTurnResponse toResponse(GemmaTurn turn, boolean debug) {
        return new GemmaTurnResponse(turn.battle(), turn.skipped(), AgentResponse.from(turn.agent(), costs, debug));
    }

    /** Un cliente que se fue no debe romper el turno: el modelo termina igual, solo se deja de avisar. */
    private static void send(SseEmitter emitter, String name, Object data) {
        try {
            emitter.send(SseEmitter.event().name(name).data(data, MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException gone) {
            // conexión cerrada
        }
    }
}
