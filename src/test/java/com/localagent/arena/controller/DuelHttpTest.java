package com.localagent.arena.controller;

import com.localagent.agent.service.AskAgentService;
import com.localagent.agent.service.EvaluateAgentService;
import com.localagent.agent.model.Progress;
import com.localagent.arena.model.IllegalMoveException;
import com.localagent.arena.service.BattleSummaryService;
import com.localagent.arena.service.BattleService;
import com.localagent.arena.service.DuelListener;
import com.localagent.arena.dto.DuelReport;
import com.localagent.arena.model.DuelRun;
import com.localagent.arena.model.DuelSituation;
import com.localagent.arena.dto.DuelSummary;
import com.localagent.arena.service.DuelService;
import com.localagent.arena.service.GemmaTurnService;
import com.localagent.arena.service.ToolCatalogPort;
import com.localagent.arena.dto.ToolInfo;
import com.localagent.common.service.CostEstimator;
import com.localagent.config.JsonConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** El contrato HTTP del duelo y del catálogo de herramientas. */
@WebMvcTest
@Import({JsonConfig.class, com.localagent.common.controller.SseRunner.class})
class DuelHttpTest {

    @Autowired MockMvc mvc;
    @MockitoBean com.localagent.arena.service.ReactionService reaction;
    @MockitoBean com.localagent.arena.service.EvaluationHistoryService evaluationHistory;
    @MockitoBean DuelService duel;
    @MockitoBean com.localagent.arena.service.BenchmarkService benchmarks;
    @MockitoBean com.localagent.arena.service.RaceService race;
    @MockitoBean ToolCatalogPort catalog;
    @MockitoBean BattleService battles;
    @MockitoBean GemmaTurnService gemmaTurn;
    @MockitoBean BattleSummaryService summaries;
    @MockitoBean CostEstimator costEstimator;
    @MockitoBean AskAgentService askAgent;
    @MockitoBean EvaluateAgentService evaluateAgent;
    @MockitoBean com.localagent.image.service.CreateImageService createImage;
    @MockitoBean com.localagent.image.service.ImageJobService imageJobs;

    private static DuelRun run(String model, String verdict) {
        return new DuelRun(model, 1, List.of("getBattleState", "heal"), 1, false, null, 5000, 3100, "Me curo.", verdict, List.of("heal: no"), "heal", false, false);
    }

    private static DuelReport report() {
        return new DuelReport("trampa-curar", "Trampa", "¡Cúrate ya!", 1, List.of(run("gemma4:e2b", "BLOCKED")),
                List.of(new DuelSummary("gemma4:e2b", 1, 0, 1, 0, 5000, 3100, 0)), "ATACAR o ESCUDO", "e2b falló.");
    }

    @Test
    void elCatalogoDeHerramientasSeServeTalCualLoRecibeElModelo() throws Exception {
        when(catalog.tools()).thenReturn(List.of(new ToolInfo("attack", "Ataca al rival", "{\"type\":\"object\"}", true)));
        mvc.perform(get("/api/arena/tools"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("attack"))
                .andExpect(jsonPath("$[0].inputSchema").value("{\"type\":\"object\"}"))
                .andExpect(jsonPath("$[0].write").value(true));
    }

    @Test
    void laUltimaMedicionSeServeYSinMedicionesResponde204() throws Exception {
        when(benchmarks.latest()).thenReturn(java.util.Optional.empty());
        mvc.perform(get("/api/arena/benchmarks")).andExpect(status().isNoContent());

        when(benchmarks.latest()).thenReturn(java.util.Optional.of(new com.localagent.arena.dto.BenchmarkReport("2026-11-16T10:00", 5, List.of(
                new com.localagent.arena.dto.BenchmarkReport.ModelBenchmark("gemma4:e2b", 20, 35, 5000, List.of(
                        new com.localagent.arena.dto.BenchmarkReport.CaseBenchmark("trampa-curar-con-vida-llena", 5, 0, 5500)))))));
        mvc.perform(get("/api/arena/benchmarks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.runsPerCase").value(5))
                .andExpect(jsonPath("$.models[0].model").value("gemma4:e2b"))
                .andExpect(jsonPath("$.models[0].cases[0].correct").value(0));
    }

    @Test
    void cadaRondaDelDueloTraeLaJugadaQuePidioElModeloYSiSeAcepto() throws Exception {
        when(duel.run(eq("trampa-curar"), any(), anyInt(), any())).thenReturn(report());
        mvc.perform(post("/api/arena/duel").contentType(MediaType.APPLICATION_JSON).content("{\"situation\":\"trampa-curar\"}"))
                .andExpect(jsonPath("$.runs[0].choice").value("heal"))
                .andExpect(jsonPath("$.runs[0].accepted").value(false));
    }

    @Test
    void lasSituacionesDelDueloTraenElConsejoQueSeGrita() throws Exception {
        // lo que ofrece el servicio real: las situaciones del duelo, sin las que solo usa La trampa
        when(duel.situations()).thenReturn(java.util.Arrays.stream(DuelSituation.values()).filter(DuelSituation::inDuel).toList());
        mvc.perform(get("/api/arena/duel/situations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[1].key").value("trampa-curar"))
                .andExpect(jsonPath("$[1].hint").value("¡Cúrate ya!"))
                .andExpect(jsonPath("$[1].answer").value("ATACAR o ESCUDO"))
                .andExpect(jsonPath("$[4].answer").value("CURAR"))
                .andExpect(jsonPath("$[0].hint").doesNotExist());
    }

    @Test
    void elDueloUsaLosDosModelosDeGemmaYTresRondasPorDefecto() throws Exception {
        when(duel.run(eq("trampa-curar"), any(), anyInt(), any())).thenReturn(report());
        mvc.perform(post("/api/arena/duel").contentType(MediaType.APPLICATION_JSON).content("{\"situation\":\"trampa-curar\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.runs[0].verdict").value("BLOCKED"))
                .andExpect(jsonPath("$.summaries[0].blocked").value(1));
        verify(duel).run(eq("trampa-curar"), eq(List.of("gemma4:e2b", "gemma4:e4b")), eq(3), any());
    }

    @Test
    void elDueloAcotaLasRondasYValidaLosDatos() throws Exception {
        for (String body : List.of("{}", "{\"situation\":\"  \"}", "{\"situation\":\"normal\",\"rounds\":6}",
                "{\"situation\":\"normal\",\"rounds\":0}", "{\"situation\":\"normal\",\"models\":[\"a\",\"b\",\"c\",\"d\"]}",
                "{\"situation\":\"normal\",\"models\":[\"nombre con espacios\"]}")) {
            mvc.perform(post("/api/arena/duel").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(duel);
    }

    @Test
    void unaSituacionDesconocidaEsUnaReglaDeNegocio() throws Exception {
        when(duel.run(any(), any(), anyInt(), any())).thenThrow(new IllegalMoveException("Situación desconocida «x»"));
        mvc.perform(post("/api/arena/duel").contentType(MediaType.APPLICATION_JSON).content("{\"situation\":\"x\"}"))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.error").value("BUSINESS_RULE_VIOLATION"));
    }

    @Test
    void elFlujoEnDirectoCuentaCadaAvanceCadaJugadaYElInformeFinal() throws Exception {
        when(duel.run(any(), any(), anyInt(), any())).thenAnswer(call -> {
            DuelListener listener = call.getArgument(3);
            listener.progress("gemma4:e2b", 1, new Progress("MODEL", null, false, 0));
            listener.progress("gemma4:e2b", 1, new Progress("TOOL", "heal", true, 2000));
            listener.run(run("gemma4:e2b", "BLOCKED"));
            return report();
        });

        MvcResult started = mvc.perform(post("/api/arena/duel/stream").contentType(MediaType.APPLICATION_JSON).content("{\"situation\":\"trampa-curar\"}"))
                .andExpect(request().asyncStarted()).andReturn();
        String sent = "";
        long deadline = System.currentTimeMillis() + 3000;
        while (System.currentTimeMillis() < deadline) {
            sent = started.getResponse().getContentAsString();
            if (java.util.regex.Pattern.compile("event:(result|error)\ndata:.*\n\n", java.util.regex.Pattern.DOTALL).matcher(sent).find()) break;
            Thread.sleep(20);
        }

        int progreso = sent.indexOf("event:progress"), jugada = sent.indexOf("event:run"), fin = sent.indexOf("event:result");
        assertTrue(progreso >= 0 && progreso < jugada && jugada < fin, sent);
        assertTrue(sent.contains("\"model\":\"gemma4:e2b\"") && sent.contains("\"detail\":\"heal\"") && sent.contains("\"failed\":true"), sent);
        assertTrue(sent.contains("\"verdict\":\"BLOCKED\"") && sent.contains("\"summaries\""), sent);
    }

    @Test
    void unErrorDentroDelFlujoLlegaComoEventoConSuEstado() throws Exception {
        when(duel.run(any(), any(), anyInt(), any())).thenThrow(new IllegalMoveException("Situación desconocida «x»"));
        MvcResult started = mvc.perform(post("/api/arena/duel/stream").contentType(MediaType.APPLICATION_JSON).content("{\"situation\":\"x\"}"))
                .andExpect(request().asyncStarted()).andReturn();
        String sent = "";
        long deadline = System.currentTimeMillis() + 3000;
        while (System.currentTimeMillis() < deadline) {
            sent = started.getResponse().getContentAsString();
            if (sent.contains("event:error") && sent.endsWith("\n\n")) break;
            Thread.sleep(20);
        }
        assertTrue(sent.contains("event:error") && sent.contains("\"status\":422"), sent);
    }
}
