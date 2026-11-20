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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
}
