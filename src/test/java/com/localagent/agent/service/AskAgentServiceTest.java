package com.localagent.agent.service;

import com.localagent.agent.service.impl.AskAgentServiceImpl;

import com.localagent.common.service.ModelGate;
import com.localagent.common.model.ModelPolicy;
import com.localagent.common.model.ModelNotAllowedException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import com.localagent.agent.dto.ModelStatus;
import com.localagent.agent.model.AgentIntent;
import com.localagent.agent.model.AgentOptions;
import com.localagent.agent.model.AgentResult;
import com.localagent.agent.model.AgentTrace;
import com.localagent.agent.model.Classification;
import com.localagent.agent.model.ModelReply;
import com.localagent.common.service.impl.ModelGateImpl;

/**
 * El usuario ve siempre el texto real del modelo, la intención se deduce de las herramientas usadas y solo se pregunta
 * al modelo cuando no hubo ninguna (hallazgo del QA: el paso de clasificación reescribía la respuesta y costaba ~9 s).
 */
class AskAgentServiceTest {

    private static final ModelGate GATE = new ModelGateImpl(1, java.time.Duration.ofMillis(50));
    private static final ModelPolicy POLICY = new ModelPolicy(Set.of("m", "gemma4:e2b"));

    private final List<String> classifyCalls = new ArrayList<>();
    private AgentIntent classifyResult = AgentIntent.OUT_OF_SCOPE;

    /** Modelo falso: devuelve un texto fijo y deja en la traza las herramientas que se le indiquen. */
    private AgentResult run(String modelText, TraceFill fill) {
        TraceHolder holder = new TraceHolder();
        AgentTracePort trace = new AgentTracePort() {
            public void begin() { }
            public void toolExecuted(String tool, Object result, boolean write) { holder.used.add(tool); holder.write |= write; }
            public void toolFailed(String tool, String error, boolean write) { holder.used.add(tool); holder.errors.add(error); holder.write |= write; }
            public AgentTrace end() { return new AgentTrace(holder.used, Map.of(), holder.errors, holder.write,
                    holder.used.stream().map(t -> new AgentTrace.ToolCall(t, 5, false)).toList()); }
        };
        AiModelPort model = new AiModelPort() {
            public ModelReply ask(String message, AgentOptions options) {
                fill.apply(trace);
                return new ModelReply(modelText, null, "m");
            }
            public AgentIntent classify(String question, String answer, AgentOptions options) {
                classifyCalls.add(question);
                return classifyResult;
            }
            public ModelStatus status() { return null; }
        };
        return new AskAgentServiceImpl(model, trace, POLICY, GATE).ask("pregunta", AgentOptions.defaults());
    }

    private interface TraceFill { void apply(AgentTracePort t); }

    private static final class TraceHolder {
        final List<String> used = new ArrayList<>();
        final List<String> errors = new ArrayList<>();
        boolean write;
    }

    @Test
    void elResultadoLlevaCuandoTerminoCadaHerramientaParaPartirElTiempo() {
        AgentResult r = run("Orden creada.", t -> { t.toolExecuted("getLowStockProducts", List.of(), false); t.toolExecuted("createRestockOrder", Map.of(), true); });
        assertEquals(List.of("getLowStockProducts", "createRestockOrder"), r.toolCalls().stream().map(AgentTrace.ToolCall::tool).toList());
        assertTrue(run("Sin herramientas.", t -> { }).toolCalls().isEmpty());
    }

    @Test
    void losTokensDelModeloLleganAlResultadoYSinCifrasSiguenSiendoNull() {
        AgentTracePort trace = new AgentTracePort() {
            public void begin() { }
            public void toolExecuted(String tool, Object result, boolean write) { }
            public void toolFailed(String tool, String error, boolean write) { }
            public AgentTrace end() { return new AgentTrace(List.of(), Map.of(), List.of(), false); }
        };
        java.util.function.Function<com.localagent.common.model.TokenUsage, AgentResult> ask = usage -> new AskAgentServiceImpl(new AiModelPort() {
            public ModelReply ask(String message, AgentOptions options) { return new ModelReply("ok", null, "m", usage); }
            public AgentIntent classify(String question, String answer, AgentOptions options) { return AgentIntent.QUERY; }
            public ModelStatus status() { return null; }
        }, trace, POLICY, GATE).ask("pregunta", AgentOptions.defaults());

        assertEquals(new com.localagent.common.model.TokenUsage(100, 20), ask.apply(new com.localagent.common.model.TokenUsage(100, 20)).tokens());
        assertNull(ask.apply(null).tokens());
    }

    @Test
    void losTokensDeLaClasificacionSeSumanALosDeLaRespuesta() {
        AgentTracePort trace = new AgentTracePort() {
            public void begin() { }
            public void toolExecuted(String tool, Object result, boolean write) { }
            public void toolFailed(String tool, String error, boolean write) { }
            public AgentTrace end() { return new AgentTrace(List.of(), Map.of(), List.of(), false); }
        };
        java.util.function.BiFunction<com.localagent.common.model.TokenUsage, com.localagent.common.model.TokenUsage, AgentResult> ask =
                (answer, classification) -> new AskAgentServiceImpl(new AiModelPort() {
                    public ModelReply ask(String message, AgentOptions options) { return new ModelReply("París", null, "m", answer); }
                    public AgentIntent classify(String question, String a, AgentOptions options) { return AgentIntent.OUT_OF_SCOPE; }
                    public Classification classifyWithUsage(String question, String a, AgentOptions options) {
                        return new Classification(AgentIntent.OUT_OF_SCOPE, classification);
                    }
                    public ModelStatus status() { return null; }
                }, trace, POLICY, GATE).ask("¿Cuál es la capital de Francia?", AgentOptions.defaults());

        // Caso medido: responder 1.000 + 8, clasificar 104 + 16 = 1.128 tokens reales (la API mostraba 1.008).
        var total = ask.apply(new com.localagent.common.model.TokenUsage(1000, 8),
                new com.localagent.common.model.TokenUsage(104, 16)).tokens();
        assertEquals(1128, total.totalTokens());
        assertEquals(1104, total.promptTokens());
        assertEquals(24, total.completionTokens());
        // Si la clasificación no informó cifras se conserva lo medido; si la respuesta no las informó, no se inventan.
        assertEquals(1008, ask.apply(new com.localagent.common.model.TokenUsage(1000, 8), null).tokens().totalTokens());
        assertNull(ask.apply(null, new com.localagent.common.model.TokenUsage(104, 16)).tokens());
    }

    @Test
    void consultaDeSoloLecturaEsQueryYNoLlamaAlClasificador() {
        AgentResult r = run("Hay 3 productos críticos.", t -> t.toolExecuted("getLowStockProducts", List.of(), false));
        assertEquals(AgentIntent.QUERY, r.intent());
        assertEquals("Hay 3 productos críticos.", r.message());
        assertEquals(List.of(), classifyCalls);
    }

    @Test
    void unaHerramientaDeEscrituraEsActionAunqueHayaFallado() {
        AgentResult exito = run("Orden creada.", t -> t.toolExecuted("createRestockOrder", Map.of(), true));
        assertEquals(AgentIntent.ACTION, exito.intent());
        AgentResult fallo = run("No se creó nada.", t -> t.toolFailed("createRestockOrder", "ya alcanza el objetivo", true));
        assertEquals(AgentIntent.ACTION, fallo.intent());
        assertEquals(List.of(), classifyCalls);
    }

    @Test
    void sinHerramientasSePreguntaAlModeloSoloLaIntencionYElTextoQuedaIntacto() {
        classifyResult = AgentIntent.OUT_OF_SCOPE;
        AgentResult r = run("¡Hola! ¿En qué puedo ayudarte?", t -> { });
        assertEquals(AgentIntent.OUT_OF_SCOPE, r.intent());
        assertEquals("¡Hola! ¿En qué puedo ayudarte?", r.message());   // no se reescribe como "El usuario saludó…"
        assertEquals(List.of("pregunta"), classifyCalls);
    }

    @Test
    void siElClasificadorFallaElUsuarioIgualVeLaRespuesta() {
        classifyResult = null;
        AgentResult r = run("La capital de Francia es París.", t -> { });
        assertNull(r.intent());
        assertEquals("La capital de Francia es París.", r.message());
    }

    @Test
    void unaRespuestaVaciaNoSeClasificaYSeInformaDeLoOcurrido() {
        AgentResult r = run("   ", t -> { });
        assertEquals("El modelo no devolvió texto.", r.message());
        assertNull(r.intent());
        assertEquals(List.of(), classifyCalls);
    }

    @Test
    void unModeloNoPermitidoSeRechazaAntesDeLlamarAlModelo() {
        List<String> askCalls = new ArrayList<>();
        AgentTracePort trace = new AgentTracePort() {
            public void begin() { }
            public void toolExecuted(String tool, Object result, boolean write) { }
            public void toolFailed(String tool, String error, boolean write) { }
            public AgentTrace end() { return new AgentTrace(List.of(), Map.of(), List.of(), false); }
        };
        AiModelPort model = new AiModelPort() {
            public ModelReply ask(String message, AgentOptions options) { askCalls.add(message); return new ModelReply("x", null, "m"); }
            public AgentIntent classify(String question, String answer, AgentOptions options) { return null; }
            public ModelStatus status() { return null; }
        };
        AskAgentServiceImpl useCase = new AskAgentServiceImpl(model, trace, POLICY, GATE);

        assertThrows(ModelNotAllowedException.class, () -> useCase.ask("hola", new AgentOptions("gemma4:31b", false)));
        assertEquals(List.of(), askCalls);   // el modelo enorme nunca se llegó a cargar

        useCase.ask("hola", new AgentOptions("gemma4:e2b", false));   // uno permitido sí pasa
        assertEquals(List.of("hola"), askCalls);
    }
}
