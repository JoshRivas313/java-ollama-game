package com.localagent.agent.ai;

import com.localagent.agent.model.AgentIntent;
import com.localagent.agent.model.AgentOptions;
import com.localagent.agent.model.ModelReply;
import com.localagent.agent.dto.ModelStatus;
import com.localagent.agent.model.AgentExecutionException;
import com.localagent.common.model.ModelUnavailableException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.ollama.api.ThinkOption;
import org.springframework.web.client.ResourceAccessException;

import java.net.ConnectException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import com.localagent.agent.ai.impl.AiModelPortImpl;

/**
 * El adaptador de Ollama sin Ollama: se simula el ChatClient para comprobar lo que el adaptador pide al modelo y
 * cómo traduce lo que recibe (texto sin reescribir, razonamiento solo si se pide, errores con causa clara).
 */
class SpringAiChatClientAdapterTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-10-06T15:00:00Z"), ZoneOffset.UTC);

    private final ChatClient toolClient = mock(ChatClient.class, RETURNS_DEEP_STUBS);
    private final ChatClient structuringClient = mock(ChatClient.class, RETURNS_DEEP_STUBS);
    private final AiModelPortImpl adapter =
            new AiModelPortImpl(toolClient, structuringClient, CLOCK, "http://localhost:1", "gemma4:e4b");

    private final ArgumentCaptor<String> system = ArgumentCaptor.forClass(String.class);
    private final ArgumentCaptor<String> user = ArgumentCaptor.forClass(String.class);
    private final ArgumentCaptor<OllamaChatOptions> options = ArgumentCaptor.forClass(OllamaChatOptions.class);

    private static ChatResponse response(String text, String thinking) {
        AssistantMessage message = new AssistantMessage(text);
        return new ChatResponse(List.of(thinking == null ? new Generation(message)
                : new Generation(message, ChatGenerationMetadata.builder().metadata("thinking", thinking).build())));
    }

    private static ChatResponse responseWithUsage(String text, int prompt, int completion) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))),
                org.springframework.ai.chat.metadata.ChatResponseMetadata.builder()
                        .usage(new org.springframework.ai.chat.metadata.DefaultUsage(prompt, completion)).build());
    }

    /** Programa lo que devuelve el cliente con herramientas y deja capturados los argumentos de la llamada. */
    private void toolClientReturns(ChatResponse response) {
        when(toolClient.prompt().system(system.capture()).user(user.capture()).options(options.capture())
                .call().chatResponse()).thenReturn(response);
    }

    @Test
    void devuelveLosTokensQueInformaElModeloSinInventarNiSumarNada() {
        toolClientReturns(responseWithUsage("Hay 3.", 812, 47));

        com.localagent.common.model.TokenUsage usage = adapter.ask("pregunta", new AgentOptions(null, false)).usage();

        assertEquals(812, usage.promptTokens());
        assertEquals(47, usage.completionTokens());
        assertEquals(859, usage.totalTokens());
    }

    @Test
    void sinCifrasDelModeloLosTokensSonNullYNoCeroPorqueCeroSeriaUnDatoFalso() {
        toolClientReturns(response("Hay 3.", null));
        assertNull(adapter.ask("pregunta", new AgentOptions(null, false)).usage());

        toolClientReturns(responseWithUsage("Hay 3.", 0, 0));
        assertNull(adapter.ask("pregunta", new AgentOptions(null, false)).usage());
    }

    private void toolClientThrows(RuntimeException error) {
        when(toolClient.prompt().system(anyString()).user(anyString()).options(options.capture())
                .call().chatResponse()).thenThrow(error);
    }

    // ---------- ask ----------

    @Test
    void devuelveElTextoDelModeloSinReescribirloYSinRazonamientoSiNoSePide() {
        toolClientReturns(response("  ¡Hola! Soy tu asistente.\n", "pensando en voz baja"));

        ModelReply reply = adapter.ask("hola", AgentOptions.defaults());

        assertEquals("¡Hola! Soy tu asistente.", reply.text());
        assertNull(reply.thinking(), "sin thinking solicitado no se expone el razonamiento");
        assertEquals("gemma4:e4b", reply.model());
    }

    @Test
    void conThinkingSolicitadoDevuelveElRazonamiento() {
        toolClientReturns(response("Hay 3 productos.", "El usuario pide stock crítico; llamo a la herramienta."));

        ModelReply reply = adapter.ask("stock crítico", new AgentOptions(null, true));

        assertEquals("El usuario pide stock crítico; llamo a la herramienta.", reply.thinking());
        assertEquals("Hay 3 productos.", reply.text());
    }

    @Test
    void sinThinkingSolicitadoLoDesactivaDeFormaExplicita() {
        // Hallazgo de rendimiento: Ollama razona por defecto y eso triplicaba la latencia.
        toolClientReturns(response("ok", null));

        adapter.ask("pregunta", new AgentOptions(null, false));
        assertEquals(ThinkOption.ThinkBoolean.DISABLED, options.getValue().getThinkOption());

        adapter.ask("pregunta", new AgentOptions(null, true));
        assertEquals(ThinkOption.ThinkBoolean.ENABLED, options.getValue().getThinkOption());
    }

    @Test
    void usaElModeloPedidoEnLaConsultaOElConfiguradoPorDefecto() {
        toolClientReturns(response("ok", null));

        assertEquals("gemma4:e2b", adapter.ask("p", new AgentOptions("gemma4:e2b", false)).model());
        assertEquals("gemma4:e2b", options.getValue().getModel());

        assertEquals("gemma4:e4b", adapter.ask("p", new AgentOptions("  ", false)).model());
        assertEquals("gemma4:e4b", options.getValue().getModel());
    }

    @Test
    void elPromptDelSistemaLlevaLaFechaDeHoyYElMensajeDelUsuarioVaIntacto() {
        toolClientReturns(response("ok", null));

        adapter.ask("¿Cuánto se vendió ayer?", AgentOptions.defaults());

        assertTrue(system.getValue().contains("Hoy es 2026-10-06"), system.getValue());
        assertTrue(system.getValue().contains("getBattleState"), "el prompt dice que primero se mira la batalla");
        assertEquals("¿Cuánto se vendió ayer?", user.getValue());
        assertFalse(system.getValue().contains("additionalProperties"), "el esquema JSON no debe ir en el prompt con tools");
    }

    @Test
    void unaRespuestaSinTextoDevuelveTextoVacioEnLugarDeFallar() {
        toolClientReturns(response("", null));
        assertEquals("", adapter.ask("p", AgentOptions.defaults()).text());

        toolClientReturns(null);
        assertEquals("", adapter.ask("p", AgentOptions.defaults()).text());
    }

    // ---------- errores ----------

    @Test
    void unaConexionRechazadaEsModeloNoDisponibleConUnMensajeQueDiceQueRevisar() {
        toolClientThrows(new RuntimeException("I/O", new ConnectException("Connection refused")));

        ModelUnavailableException e = assertThrows(ModelUnavailableException.class,
                () -> adapter.ask("p", new AgentOptions("gemma4:e2b", false)));

        assertTrue(e.getMessage().contains("http://localhost:1") && e.getMessage().contains("gemma4:e2b"), e.getMessage());
    }

    @Test
    void unErrorDeAccesoDelClienteHttpTambienEsModeloNoDisponible() {
        toolClientThrows(new ResourceAccessException("I/O error on POST request"));
        assertThrows(ModelUnavailableException.class, () -> adapter.ask("p", AgentOptions.defaults()));
    }

    @Test
    void otroFalloEsUnErrorDeEjecucionQueNombraElModeloSinCopiarElTextoDelProveedor() {
        toolClientThrows(new IllegalStateException("el modelo devolvió basura"));

        AgentExecutionException e = assertThrows(AgentExecutionException.class,
                () -> adapter.ask("p", AgentOptions.defaults()));

        assertTrue(e.getMessage().contains("gemma4:e4b"), e.getMessage());
        assertFalse(e.getMessage().contains("basura"), "el detalle del proveedor va en la causa, no en el mensaje");
        assertTrue(e.getCause().getMessage().contains("basura"));
    }

    @Test
    void unModeloSinDescargarEsModeloNoDisponibleConLaOrdenParaDescargarlo() {
        toolClientThrows(new RuntimeException("HTTP 404 - {\"error\":\"model 'gemma4:e2b' not found\"}"));

        ModelUnavailableException e = assertThrows(ModelUnavailableException.class,
                () -> adapter.ask("p", new AgentOptions("gemma4:e2b", false)));

        assertTrue(e.getMessage().contains("ollama pull gemma4:e2b"), e.getMessage());
    }

    // ---------- classify ----------

    private void classifierReturns(String json) {
        when(structuringClient.prompt().system(anyString()).user(anyString()).options(options.capture())
                .call().chatResponse()).thenReturn(response(json, null));
    }

    @Test
    void clasificaLaPeticionConElEsquemaJsonYSinRazonamiento() {
        classifierReturns("{\"intent\":\"OUT_OF_SCOPE\"}");

        assertEquals(AgentIntent.OUT_OF_SCOPE, adapter.classify("¿capital de Francia?", "París", AgentOptions.defaults()));

        assertNotNull(options.getValue().getFormat(), "debe pedir salida con el esquema JSON nativo");
        assertEquals(ThinkOption.ThinkBoolean.DISABLED, options.getValue().getThinkOption());
        assertEquals("gemma4:e4b", options.getValue().getModel());
    }

    @Test
    void laClasificacionInformaLosTokensQueConsumio() {
        when(structuringClient.prompt().system(anyString()).user(anyString()).options(options.capture())
                .call().chatResponse()).thenReturn(responseWithUsage("{\"intent\":\"OUT_OF_SCOPE\"}", 104, 16));

        com.localagent.agent.model.Classification result =
                adapter.classifyWithUsage("¿capital de Francia?", "París", AgentOptions.defaults());

        assertEquals(AgentIntent.OUT_OF_SCOPE, result.intent());
        assertEquals(120, result.usage().totalTokens());
    }

    @Test
    void laPreguntaDelUsuarioViajaComoValorNoComoParteDeLaPlantilla() {
        ArgumentCaptor<String> classifyUser = ArgumentCaptor.forClass(String.class);
        when(structuringClient.prompt().system(anyString()).user(classifyUser.capture()).options(options.capture())
                .call().chatResponse()).thenReturn(response("{\"intent\":\"QUERY\"}", null));

        // Llaves y marcas que una plantilla interpretaría si se concatenaran dentro de ella.
        String hostile = "{today} <b>x</b> {question} $a$";
        adapter.classify(hostile, "r", AgentOptions.defaults());

        assertTrue(classifyUser.getValue().contains(hostile), classifyUser.getValue());
        assertTrue(classifyUser.getValue().startsWith("Petición del usuario:"), classifyUser.getValue());
    }

    @Test
    void reconoceLasTresIntenciones() {
        for (AgentIntent expected : AgentIntent.values()) {
            classifierReturns("{\"intent\":\"" + expected.name() + "\"}");
            assertEquals(expected, adapter.classify("p", "r", AgentOptions.defaults()));
        }
    }

    @Test
    void siLaClasificacionFallaDevuelveNullYNuncaRompeLaConsulta() {
        classifierReturns("esto no es json");
        assertNull(adapter.classify("p", "r", AgentOptions.defaults()));

        classifierReturns("{\"intent\":\"INVENTADA\"}");
        assertNull(adapter.classify("p", "r", AgentOptions.defaults()));

        when(structuringClient.prompt().system(anyString()).user(anyString()).options(options.capture())
                .call().chatResponse()).thenThrow(new IllegalStateException("caído"));
        assertNull(adapter.classify("p", "r", AgentOptions.defaults()));
    }

    // ---------- estado ----------

    @Test
    void sinOllamaElEstadoDiceQueNoEstaDisponible() {
        ModelStatus status = adapter.status();

        assertFalse(status.available());
        assertEquals("gemma4:e4b", status.model());
        assertTrue(status.detail().contains("no responde"), status.detail());
    }
}
