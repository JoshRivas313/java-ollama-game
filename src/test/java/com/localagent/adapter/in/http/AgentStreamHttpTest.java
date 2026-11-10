package com.localagent.adapter.in.http;

import com.localagent.adapter.config.JsonConfig;
import com.localagent.application.config.CostEstimator;
import com.localagent.application.dto.AgentIntent;
import com.localagent.application.dto.AgentResult;
import com.localagent.application.dto.AgentTrace;
import com.localagent.application.dto.Progress;
import com.localagent.application.dto.ProgressListener;
import com.localagent.application.dto.TokenUsage;
import com.localagent.application.exception.ModelBusyException;
import com.localagent.application.port.in.AskAgentUseCase;
import com.localagent.application.port.in.CreateImageUseCase;
import com.localagent.application.port.in.CreateRestockOrderUseCase;
import com.localagent.application.port.in.EvaluateAgentUseCase;
import com.localagent.application.port.in.GetLowStockProductsUseCase;
import com.localagent.application.port.in.GetProductUseCase;
import com.localagent.application.port.in.GetRestockOrdersUseCase;
import com.localagent.application.port.in.GetSalesSummaryUseCase;
import com.localagent.application.port.in.ReadReceiptUseCase;
import com.localagent.application.port.in.TranscribeAudioUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * El flujo SSE de las consultas: el cliente ve cada avance mientras ocurre y al final el mismo resultado que /query, o el error
 * con el mismo cuerpo de siempre (el estado HTTP ya es 200 cuando el error ocurre, por eso viaja dentro del evento).
 */
@WebMvcTest
@Import(JsonConfig.class)
class AgentStreamHttpTest {

    @Autowired MockMvc mvc;
    @MockitoBean AskAgentUseCase askAgent;
    @MockitoBean CostEstimator costEstimator;
    @MockitoBean EvaluateAgentUseCase evaluateAgent;
    @MockitoBean CreateImageUseCase createImage;
    @MockitoBean com.localagent.application.port.in.ImageJobUseCase imageJobs;
    @MockitoBean com.localagent.application.port.in.RemoveBackgroundUseCase removeBackground;
    @MockitoBean TranscribeAudioUseCase transcribeAudio;
    @MockitoBean ReadReceiptUseCase readReceipt;
    @MockitoBean GetProductUseCase getProduct;
    @MockitoBean GetLowStockProductsUseCase getLowStock;
    @MockitoBean GetSalesSummaryUseCase getSalesSummary;
    @MockitoBean CreateRestockOrderUseCase createRestock;
    @MockitoBean GetRestockOrdersUseCase getRestockOrders;

    private String stream(String body) throws Exception {
        MvcResult started = mvc.perform(post("/api/agent/query/stream").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(request().asyncStarted()).andReturn();
        // La consulta corre en otro hilo: se espera a que el flujo traiga el resultado o el error.
        long deadline = System.currentTimeMillis() + 3000;
        while (System.currentTimeMillis() < deadline) {
            String sent = started.getResponse().getContentAsString();
            // el evento termina con una línea en blanco: antes de eso el cuerpo (data) puede estar a medias
            if (java.util.regex.Pattern.compile("event:(result|error)\ndata:.*\n\n", java.util.regex.Pattern.DOTALL).matcher(sent).find()) return sent;
            Thread.sleep(20);
        }
        return started.getResponse().getContentAsString();
    }

    private static AgentResult result() {
        return new AgentResult("Quedan 4.", AgentIntent.QUERY, "m", null, List.of("getProductByName"), 8200, Map.of(), List.of(),
                List.of(new AgentTrace.ToolCall("getProductByName", 3100, false)), new TokenUsage(1000, 90));
    }

    @Test
    void enviaCadaAvanceEnOrdenYAlFinalElMismoResultadoQueLaConsultaNormal() throws Exception {
        when(askAgent.ask(any(), any(), any())).thenAnswer(call -> {
            ProgressListener listener = call.getArgument(2);
            listener.on(new Progress("MODEL", null, false, 0));
            listener.on(new Progress("TOOL", "getProductByName", false, 3100));
            return result();
        });

        String sent = stream("{\"message\":\"stock del teclado\"}");

        int modelo = sent.indexOf("event:progress"), herramienta = sent.indexOf("\"detail\":\"getProductByName\""), fin = sent.indexOf("event:result");
        assertTrue(modelo >= 0 && modelo < herramienta && herramienta < fin, "avance del modelo, luego la herramienta, luego el resultado: " + sent);
        assertTrue(sent.contains("\"phase\":\"MODEL\"") && sent.contains("\"phase\":\"TOOL\"") && sent.contains("\"atMs\":3100"), sent);
        assertTrue(sent.contains("\"message\":\"Quedan 4.\"") && sent.contains("\"total\":1090"), "el resultado trae los tokens como /query: " + sent);
    }

    @Test
    void unErrorDelModeloLlegaComoEventoConElEstadoYElCuerpoDeSiempre() throws Exception {
        when(askAgent.ask(any(), any(), any())).thenThrow(new ModelBusyException());

        String sent = stream("{\"message\":\"hola\"}");

        assertTrue(sent.contains("event:error"), sent);
        assertTrue(sent.contains("\"status\":429") && sent.contains("\"error\":\"MODEL_BUSY\"") && sent.contains("\"success\":false"), sent);
        assertFalse(sent.contains("event:result"));
    }

    @Test
    void unaPeticionInvalidaSigueRespondiendoUn400NormalSinAbrirElFlujo() throws Exception {
        mvc.perform(post("/api/agent/query/stream").contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"   \"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(askAgent);
    }

    @Test
    void unaExcepcionInesperadaNoFiltraSuTextoAlCliente() throws Exception {
        when(askAgent.ask(any(), any(), any())).thenThrow(new IllegalStateException("secreto interno"));

        String sent = stream("{\"message\":\"hola\"}");

        assertEquals(-1, sent.indexOf("secreto"), sent);
        assertTrue(sent.contains("\"status\":500") && sent.contains("INTERNAL_ERROR"), sent);
    }
}
