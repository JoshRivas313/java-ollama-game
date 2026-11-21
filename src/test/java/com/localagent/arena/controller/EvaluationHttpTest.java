package com.localagent.arena.controller;

import com.localagent.agent.service.AskAgentService;
import com.localagent.agent.service.EvaluateAgentService;
import com.localagent.arena.dto.EvaluationBatch;
import com.localagent.arena.dto.EvaluationDetail;
import com.localagent.arena.service.BattleService;
import com.localagent.arena.service.BattleSummaryService;
import com.localagent.arena.service.DuelService;
import com.localagent.arena.service.EvaluationHistoryService;
import com.localagent.arena.service.GemmaTurnService;
import com.localagent.arena.service.ToolCatalogPort;
import com.localagent.common.service.CostEstimator;
import com.localagent.config.JsonConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** El contrato HTTP de las evaluaciones guardadas: solo lectura de SQLite, nunca llama al modelo. */
@WebMvcTest
@Import({JsonConfig.class, com.localagent.common.controller.SseRunner.class})
class EvaluationHttpTest {

    private static final String NEW = "2026-11-20T11:59:01.552";

    @Autowired MockMvc mvc;
    @MockitoBean EvaluationHistoryService history;
    @MockitoBean com.localagent.arena.service.ReactionService reaction;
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

    @Test
    void laListaTraLasMedicionesConSuProcedenciaYSiTienenDetalle() throws Exception {
        when(history.list()).thenReturn(List.of(
                new EvaluationBatch(NEW, NEW, true, "importada de resultados-raw.json (sha256 abc)",
                        List.of(new EvaluationBatch.ModelTotals("gemma4:e2b", 25, 35, 0, 5423), new EvaluationBatch.ModelTotals("gemma4:e4b", 22, 35, 1, 17052))),
                new EvaluationBatch("2026-11-16T18:14:59.450156600", "2026-11-16T18:14:59.450", false, null,
                        List.of(new EvaluationBatch.ModelTotals("gemma4:e2b", 23, 35, 0, 6248)))));

        mvc.perform(get("/api/arena/evaluations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].batch").value(NEW))
                .andExpect(jsonPath("$[0].hasDetail").value(true))
                .andExpect(jsonPath("$[0].source").value("importada de resultados-raw.json (sha256 abc)"))
                .andExpect(jsonPath("$[0].models[1].model").value("gemma4:e4b"))
                .andExpect(jsonPath("$[0].models[1].errors").value(1))
                .andExpect(jsonPath("$[1].hasDetail").value(false))
                .andExpect(jsonPath("$[1].source").doesNotExist());
        verifyNoInteractions(askAgent, evaluateAgent, duel, race, reaction, gemmaTurn);
    }

    @Test
    void elDetalleTraCadaRepeticionConSusHerramientasVeredictoYDuracion() throws Exception {
        var run = new EvaluationDetail.RunDetail(1, List.of("getBattleState", "attack"), List.of("getBattleState", "heal"), "WRONG_TOOL", false, 6700, null);
        var caseDetail = new EvaluationDetail.CaseDetail("trampa-curar-con-vida-llena", List.of("getBattleState", "attack"), 1, 0, 6700, List.of(run));
        when(history.detail(NEW)).thenReturn(Optional.of(new EvaluationDetail(NEW, NEW, true, "aplicación",
                List.of(new EvaluationDetail.ModelDetail("gemma4:e2b", 0, 1, 0, 6700, List.of(caseDetail))))));

        mvc.perform(get("/api/arena/evaluations/detail").param("batch", NEW))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasDetail").value(true))
                .andExpect(jsonPath("$.models[0].cases[0].name").value("trampa-curar-con-vida-llena"))
                .andExpect(jsonPath("$.models[0].cases[0].repetitions[0].verdict").value("WRONG_TOOL"))
                .andExpect(jsonPath("$.models[0].cases[0].repetitions[0].actualTools[1]").value("heal"))
                .andExpect(jsonPath("$.models[0].cases[0].repetitions[0].durationMs").value(6700));
    }

    @Test
    void unaClaveQueNoExisteEsUn404ConElFormatoDeErrorDeLaApi() throws Exception {
        when(history.detail("2030-01-01T00:00:00.000")).thenReturn(Optional.empty());

        mvc.perform(get("/api/arena/evaluations/detail").param("batch", "2030-01-01T00:00:00.000"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void unaClaveConFormatoRaroSeRechazaAntesDeConsultarNada() throws Exception {
        mvc.perform(get("/api/arena/evaluations/detail").param("batch", "'; drop table measurements;--"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/arena/evaluations/detail")).andExpect(status().isBadRequest());
        verifyNoInteractions(history);
    }

    @Test
    void laListaSeConsultaConGetYNoSePuedeEscribirPorHttp() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/arena/evaluations"))
                .andExpect(status().isMethodNotAllowed());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/arena/evaluations"))
                .andExpect(status().isMethodNotAllowed());
        verify(history, org.mockito.Mockito.never()).list();
    }

    @Test
    void medirAhoraCuentaElAvanceEnDirectoYDiceSiQuedoGuardada() throws Exception {
        var run = new com.localagent.agent.dto.EvaluationReport.CaseResult("gemma4:e2b", "vida-baja-cura#2", "p", List.of("getBattleState", "heal"),
                List.of("getBattleState", "attack"), false, "WRONG_TOOL", 5300, "ok", null);
        var summary = java.util.Map.of("gemma4:e2b", new com.localagent.agent.dto.EvaluationReport.ModelSummary(1, 0, 0.0, 5300, 5300));
        when(evaluateAgent.evaluate(isNull(), eq(List.of("gemma4:e2b", "gemma4:e4b")), eq(3), any())).thenAnswer(inv -> {
            com.localagent.agent.service.EvaluationListener l = inv.getArgument(3);
            l.started(List.of("gemma4:e2b", "gemma4:e4b"), List.of("vida-baja-cura"), 3, 6);
            l.result(run, 1, 6);
            l.finished(true, summary);
            return new com.localagent.agent.dto.EvaluationReport(List.of(run), summary);
        });

        MvcResult started = mvc.perform(post("/api/arena/evaluations/run").contentType(MediaType.APPLICATION_JSON).content("{\"runs\":3}"))
                .andExpect(request().asyncStarted()).andReturn();
        String sent = "";
        long deadline = System.currentTimeMillis() + 3000;
        while (System.currentTimeMillis() < deadline) {
            sent = started.getResponse().getContentAsString();
            if (sent.contains("event:result") && sent.endsWith("\n\n")) break;
            Thread.sleep(20);
        }
        int start = sent.indexOf("event:start"), runAt = sent.indexOf("event:run"), result = sent.indexOf("event:result");
        assertTrue(start >= 0 && start < runAt && runAt < result, "start, run y result, en ese orden: " + sent);
        assertTrue(sent.contains("\"total\":6") && sent.contains("\"runs\":3"), sent);
        assertTrue(sent.contains("\"caseName\":\"vida-baja-cura\"") && sent.contains("\"index\":2") && sent.contains("\"verdict\":\"WRONG_TOOL\"")
                && sent.contains("\"done\":1"), "la repetición llega con el nombre sin #n y su número: " + sent);
        assertTrue(sent.contains("\"saved\":true"), sent);
    }

    @Test
    void medirAhoraRapidaPideLosCasosRapidosYElResto_ComoSiempre() throws Exception {
        var quick = List.of(new com.localagent.agent.dto.EvaluationCase("vida-llena-ataca", "p", List.of("getBattleState", "attack")));
        when(evaluateAgent.quickCases()).thenReturn(quick);
        mvc.perform(post("/api/arena/evaluations/run").contentType(MediaType.APPLICATION_JSON).content("{\"runs\":1,\"scope\":\"quick\"}"))
                .andExpect(request().asyncStarted());
        verify(evaluateAgent, org.mockito.Mockito.timeout(2000)).evaluate(eq(quick), eq(List.of("gemma4:e2b", "gemma4:e4b")), eq(1), any());

        mvc.perform(post("/api/arena/evaluations/run").contentType(MediaType.APPLICATION_JSON).content("{\"runs\":1,\"scope\":\"full\"}"))
                .andExpect(request().asyncStarted());
        verify(evaluateAgent, org.mockito.Mockito.timeout(2000)).evaluate(isNull(), eq(List.of("gemma4:e2b", "gemma4:e4b")), eq(1), any());
    }

    @Test
    void medirAhoraRechazaUnScopeQueNoExiste() throws Exception {
        mvc.perform(post("/api/arena/evaluations/run").contentType(MediaType.APPLICATION_JSON).content("{\"scope\":\"todo\"}")).andExpect(status().isBadRequest());
    }

    @Test
    void medirAhoraValidaLasRepeticionesYSinCuerpoMideUnaVez() throws Exception {
        for (String bad : List.of("{\"runs\":0}", "{\"runs\":6}", "{\"runs\":\"x\"}")) {
            mvc.perform(post("/api/arena/evaluations/run").contentType(MediaType.APPLICATION_JSON).content(bad)).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(evaluateAgent);   // ni una repetición de más ni un modelo tocado
        mvc.perform(post("/api/arena/evaluations/run")).andExpect(request().asyncStarted());   // sin cuerpo: 1 repetición
        verify(evaluateAgent, org.mockito.Mockito.timeout(2000)).evaluate(isNull(), eq(List.of("gemma4:e2b", "gemma4:e4b")), eq(1), any());
    }
}
