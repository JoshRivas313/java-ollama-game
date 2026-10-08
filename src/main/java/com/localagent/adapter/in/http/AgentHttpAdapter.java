package com.localagent.adapter.in.http;

import com.localagent.adapter.in.http.dto.response.EvaluationReportResponse;
import com.localagent.adapter.in.http.dto.response.EvaluationCaseResponse;
import com.localagent.adapter.in.http.dto.request.AgentQueryRequest;
import com.localagent.adapter.in.http.dto.request.EvaluateRequest;
import com.localagent.adapter.in.http.dto.response.AgentResponse;
import com.localagent.adapter.in.http.dto.response.AgentStatusResponse;
import com.localagent.application.config.CostEstimator;
import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.AgentResult;
import com.localagent.application.dto.EvaluationCase;
import com.localagent.application.dto.EvaluationReport;
import com.localagent.application.dto.ModelStatus;
import com.localagent.application.port.in.AskAgentUseCase;
import com.localagent.application.port.in.EvaluateAgentUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/agent")
@Tag(name = "Agente", description = "Consultas en lenguaje natural resueltas por Gemma local con tools Java")
public class AgentHttpAdapter {

    private static final String RESTOCK_TOOL = "createRestockOrder";

    private final AskAgentUseCase askAgent;
    private final EvaluateAgentUseCase evaluateAgent;
    private final CostEstimator costs;

    public AgentHttpAdapter(AskAgentUseCase askAgent, EvaluateAgentUseCase evaluateAgent, CostEstimator costs) {
        this.askAgent = askAgent;
        this.evaluateAgent = evaluateAgent;
        this.costs = costs;
    }

    @Operation(summary = "Preguntar al agente",
            description = "El modelo decide qué tools ejecutar. La respuesta incluye las tools usadas, el tiempo y "
                    + "en `data` el resultado real de cada tool. Con un modelo local puede tardar de segundos a "
                    + "minutos.")
    @PostMapping("/query")
    public ResponseEntity<AgentResponse<Map<String, Object>>> query(@Valid @RequestBody AgentQueryRequest request) {
        return ResponseEntity.ok(toResponse(ask(request)));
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
                    + "WRONG_TOOL, MISSING_TOOL o UNNECESSARY_TOOL. Puede tardar varios minutos. OJO: si el "
                    + "modelo usa createRestockOrder por error, la orden SÍ se crea en la base de datos.")
    @PostMapping("/evaluate")
    public EvaluationReportResponse evaluate(@Valid @RequestBody(required = false) EvaluateRequest request) {
        List<EvaluationCase> cases = request == null || request.cases() == null ? null
                : request.cases().stream()
                .map(c -> new EvaluationCase(c.name(), c.prompt(), c.expectedTools())).toList();
        return EvaluationReportResponse.from(evaluateAgent.evaluate(cases, request == null ? null : request.models()));
    }

    private AgentResult ask(AgentQueryRequest request) {
        return askAgent.ask(request.message(),
                new AgentOptions(request.model(), Boolean.TRUE.equals(request.thinking())));
    }

    private AgentResponse<Map<String, Object>> toResponse(AgentResult r) {
        return new AgentResponse<>(r.success(), r.message(), r.intent() == null ? null : r.intent().name(),
                r.model(), r.thinking(), r.toolsUsed(), r.executionTimeMs(), r.data(), r.toolErrors(),
                r.toolCalls().stream().map(c -> new AgentResponse.ToolCall(c.tool(), c.atMs(), c.failed())).toList(),
                r.tokens() == null ? null : new AgentResponse.Tokens(r.tokens().promptTokens(), r.tokens().completionTokens(),
                        r.tokens().totalTokens()),
                costs.estimate(r.tokens(), r.executionTimeMs())
                        .map(c -> new AgentResponse.Cost(c.currency(), c.local(), c.cloud(), true)).orElse(null));
    }
}
