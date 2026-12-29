package com.localagent.arena.controller;

import com.localagent.agent.dto.AgentResponse;
import com.localagent.agent.model.AgentOptions;
import com.localagent.arena.dto.GemmaTurnRequest;
import com.localagent.arena.dto.GemmaTurnResponse;
import com.localagent.arena.dto.PlayerMoveRequest;
import com.localagent.arena.dto.BattleSummary;
import com.localagent.arena.service.BattleSummaryService;
import com.localagent.arena.service.BattleService;
import com.localagent.arena.dto.BattleView;
import com.localagent.arena.dto.GemmaTurn;
import com.localagent.arena.service.GemmaTurnService;
import com.localagent.arena.dto.Scoreboard;
import com.localagent.common.controller.SseRunner;
import com.localagent.common.service.CostEstimator;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.net.URI;

@RestController
@RequestMapping("/api/arena")
@Tag(name = "Arena", description = "Una batalla por turnos contra Gemma: ella elige su jugada con herramientas Java")
public class ArenaController {

    /** El modelo local puede tardar minutos; coincide con el margen de lectura hacia Ollama. */
    private static final long STREAM_TIMEOUT_MS = 600_000;
    /** Solo hay una batalla a la vez: esta es la dirección donde se consulta. */
    private static final URI CURRENT_BATTLE = URI.create("/api/arena/battles/current");

    private final BattleService battles;
    private final GemmaTurnService gemmaTurn;
    private final BattleSummaryService summaries;
    private final CostEstimator costs;
    private final SseRunner sse;

    public ArenaController(BattleService battles, GemmaTurnService gemmaTurn, BattleSummaryService summaries,
                            CostEstimator costs, SseRunner sse) {
        this.battles = battles;
        this.gemmaTurn = gemmaTurn;
        this.summaries = summaries;
        this.costs = costs;
        this.sse = sse;
    }

    @Operation(summary = "Empezar una batalla nueva", description = "Vida completa para los dos; empieza la persona.")
    @PostMapping("/battles")
    @ResponseStatus(HttpStatus.CREATED) // para que Swagger documente el 201
    public ResponseEntity<BattleView> start() {
        return ResponseEntity.created(CURRENT_BATTLE).body(battles.start());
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
    public BattleView playerItem(@Valid @RequestBody com.localagent.arena.dto.PlayerItemRequest request) {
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
        return sse.run(STREAM_TIMEOUT_MS, sink -> {
            GemmaTurn turn = gemmaTurn.play(r.message(), options(r), progress -> sink.send("progress", progress));
            sink.send("result", toResponse(turn, Boolean.TRUE.equals(r.debug())));
        });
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
}
