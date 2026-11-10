package com.localagent.agent.controller;

import com.localagent.common.controller.GlobalExceptionHandler;

import com.localagent.agent.controller.dto.EvaluationReportResponse;
import com.localagent.agent.controller.dto.EvaluationCaseResponse;
import com.localagent.agent.controller.dto.AgentQueryRequest;
import com.localagent.agent.controller.dto.EvaluateRequest;
import com.localagent.agent.controller.dto.AgentResponse;
import com.localagent.common.controller.dto.ApiFailure;
import com.localagent.common.controller.dto.ErrorResponse;
import com.localagent.common.controller.dto.UsageViews;
import com.localagent.agent.controller.dto.AgentStatusResponse;
import com.localagent.common.service.CostEstimator;
import com.localagent.agent.service.AgentOptions;
import com.localagent.agent.service.AgentResult;
import com.localagent.agent.service.EvaluationCase;
import com.localagent.agent.service.EvaluationReport;
import com.localagent.agent.service.ModelStatus;
import com.localagent.agent.service.AskAgentUseCase;
import com.localagent.agent.service.EvaluateAgentUseCase;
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
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@RestController
@RequestMapping("/api/agent")
@Tag(name = "Agente", description = "Consultas en lenguaje natural resueltas por Gemma local con tools Java")
public class AgentHttpAdapter {

    private static final String RESTOCK_TOOL = "createRestockOrder";
    /** El modelo local puede tardar minutos; coincide con el margen de lectura hacia Ollama. */
    private static final long STREAM_TIMEOUT_MS = 600_000;

    private final AskAgentUseCase askAgent;
    private final EvaluateAgentUseCase evaluateAgent;
    private final CostEstimator costs;
    private final GlobalExceptionHandler errors;
    // Un hilo por consulta en curso; el turno del modelo (ModelGate) ya limita cuántas trabajan a la vez.
    private final ExecutorService streams = Executors.newVirtualThreadPerTaskExecutor();

    public AgentHttpAdapter(AskAgentUseCase askAgent, EvaluateAgentUseCase evaluateAgent, CostEstimator costs,
                            GlobalExceptionHandler errors) {
        this.askAgent = askAgent;
        this.evaluateAgent = evaluateAgent;
        this.costs = costs;
        this.errors = errors;
    }

    @Operation(summary = "Preguntar al agente",
            description = "El modelo decide qué tools ejecutar. La respuesta incluye las tools usadas, el tiempo y "
                    + "en `data` el resultado real de cada tool. Con un modelo local puede tardar de segundos a "
                    + "minutos.")
    @PostMapping("/query")
    public ResponseEntity<AgentResponse<Map<String, Object>>> query(@Valid @RequestBody AgentQueryRequest request) {
        return ResponseEntity.ok(toResponse(ask(request)));
    }

    @Operation(summary = "Preguntar al agente viendo el avance en directo (SSE)",
            description = "Mismo resultado que /query, pero la respuesta es un flujo de eventos: `progress` cuando el modelo empieza "
                    + "y cada vez que termina una herramienta (`phase` MODEL o TOOL, `detail`, `failed`, `atMs`), y al final `result` con "
                    + "el mismo cuerpo que /query o `error` con el cuerpo de error de siempre y su `status`. Así el cliente ve que "
                    + "algo ocurre a los pocos segundos en lugar de esperar a la respuesta completa. La validación de la petición "
                    + "sigue respondiendo un 400 normal antes de abrir el flujo.")
    @PostMapping(value = "/query/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter queryStream(@Valid @RequestBody AgentQueryRequest request) {
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        streams.execute(() -> {
            try {
                AgentResult r = askAgent.ask(request.message(),
                        new AgentOptions(request.model(), Boolean.TRUE.equals(request.thinking())),
                        progress -> send(emitter, "progress", progress));
                send(emitter, "result", toResponse(r));
            } catch (Exception e) {
                ResponseEntity<ErrorResponse> failure = errors.translate(e);
                send(emitter, "error", new ApiFailure(failure.getStatusCode().value(), failure.getBody()));
            } finally {
                emitter.complete();
            }
        });
        return emitter;
    }

    /** Un cliente que se fue no debe romper la consulta: el modelo termina igual, solo se deja de avisar. */
    private static void send(SseEmitter emitter, String name, Object data) {
        try {
            emitter.send(SseEmitter.event().name(name).data(data, MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException gone) {
            // conexión cerrada
        }
    }

    @Operation(summary = "Pedir una acción de reposición",
            description = "Igual que /query, pero responde 201 cuando el agente realmente creó una orden de "
                    + "reposición (modifica la base de datos).")
    @PostMapping("/actions/restock")
    public ResponseEntity<AgentResponse<Map<String, Object>>> restock(
            @Valid @RequestBody AgentQueryRequest request) {
        AgentResult result = ask(request);
        boolean created = result.data().containsKey(RESTOCK_TOOL);
        return ResponseEntity.status(created ? HttpStatus.CREATED : HttpStatus.OK).body(toResponse(result));
    }

    @Operation(summary = "Estado del modelo local",
            description = "READY si Ollama responde y el modelo está descargado; UNAVAILABLE en otro caso.")
    @GetMapping("/status")
    public AgentStatusResponse status() {
        ModelStatus s = askAgent.status();
        return new AgentStatusResponse(s.available() ? "READY" : "UNAVAILABLE", s.model(), s.runtime(), true, false,
                s.detail());
    }

    @Operation(summary = "Casos de evaluación por defecto",
            description = "Incluye casos normales y 'trampas' para provocar tools incorrectas o innecesarias.")
    @GetMapping("/evaluate/cases")
    public List<EvaluationCaseResponse> defaultCases() {
        return evaluateAgent.defaultCases().stream().map(EvaluationCaseResponse::from).toList();
    }

    @Operation(summary = "Evaluar selección de tools y latencia por modelo",
            description = "Ejecuta cada caso con cada modelo, en secuencia, y clasifica el resultado: CORRECT, "
                    + "WRONG_TOOL, MISSING_TOOL o UNNECESSARY_TOOL. Con `runs` (1 a 5) repite cada caso para ver con qué frecuencia falla. Puede tardar varios minutos. OJO: si el "
                    + "modelo usa createRestockOrder por error, la orden SÍ se crea en la base de datos.")
    @PostMapping("/evaluate")
    public EvaluationReportResponse evaluate(@Valid @RequestBody(required = false) EvaluateRequest request) {
        List<EvaluationCase> cases = request == null || request.cases() == null ? null
                : request.cases().stream()
                .map(c -> new EvaluationCase(c.name(), c.prompt(), c.expectedTools())).toList();
        return EvaluationReportResponse.from(evaluateAgent.evaluate(cases, request == null ? null : request.models(),
                request == null || request.runs() == null ? 1 : request.runs()));
    }

    private AgentResult ask(AgentQueryRequest request) {
        return askAgent.ask(request.message(),
                new AgentOptions(request.model(), Boolean.TRUE.equals(request.thinking())));
    }

    private AgentResponse<Map<String, Object>> toResponse(AgentResult r) {
        return new AgentResponse<>(r.success(), r.message(), r.intent() == null ? null : r.intent().name(),
                r.model(), r.thinking(), r.toolsUsed(), r.executionTimeMs(), r.data(), r.toolErrors(),
                r.toolCalls().stream().map(c -> new AgentResponse.ToolCall(c.tool(), c.atMs(), c.failed())).toList(),
                UsageViews.tokens(r.tokens()), UsageViews.cost(costs, r.tokens(), r.executionTimeMs()));
    }
}
