package com.localagent.arena.controller;

import com.localagent.agent.service.AskAgentService;
import com.localagent.agent.service.EvaluateAgentService;
import com.localagent.arena.service.BattleSummaryService;
import com.localagent.arena.service.BattleService;
import com.localagent.arena.service.DuelService;
import com.localagent.arena.service.GemmaTurnService;
import com.localagent.arena.dto.RaceFinish;
import com.localagent.arena.service.RaceListener;
import com.localagent.arena.dto.RaceReport;
import com.localagent.arena.dto.RaceUpdate;
import com.localagent.arena.service.RaceService;
import com.localagent.arena.service.ToolCatalogPort;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** El contrato HTTP de la carrera de dibujo. */
@WebMvcTest
@Import({JsonConfig.class, com.localagent.common.controller.SseRunner.class})
class RaceHttpTest {

    @Autowired MockMvc mvc;
    @MockitoBean com.localagent.arena.service.ReactionService reaction;
    @MockitoBean com.localagent.arena.service.EvaluationHistoryService evaluationHistory;
    @MockitoBean RaceService race;
    @MockitoBean DuelService duel;
    @MockitoBean com.localagent.arena.service.BenchmarkService benchmarks;
    @MockitoBean ToolCatalogPort catalog;
    @MockitoBean BattleService battles;
    @MockitoBean GemmaTurnService gemmaTurn;
    @MockitoBean BattleSummaryService summaries;
    @MockitoBean CostEstimator costEstimator;
    @MockitoBean AskAgentService askAgent;
    @MockitoBean EvaluateAgentService evaluateAgent;
    @MockitoBean com.localagent.image.service.CreateImageService createImage;
    @MockitoBean com.localagent.image.service.ImageJobService imageJobs;

    private static final String SVG = "<svg xmlns=\"http://www.w3.org/2000/svg\"><circle cx=\"5\" cy=\"5\" r=\"2\"/></svg>";

    @Test
    void laCarreraSeCuentaEnDirectoConStartUpdateFinishYResult() throws Exception {
        RaceFinish e2b = new RaceFinish("gemma4:e2b", true, SVG, null, 1, 1, 0, 40, 9000, 700, false);
        RaceFinish e4b = new RaceFinish("gemma4:e4b", true, SVG, null, 3, 2, 0, 90, 21000, 900, false);
        when(race.run(eq("Un gato"), eq(List.of("gemma4:e2b", "gemma4:e4b")), any(), any())).thenAnswer(inv -> {
            RaceListener l = inv.getArgument(3);
            l.started(List.of("gemma4:e2b", "gemma4:e4b"));
            l.update(new RaceUpdate("gemma4:e2b", SVG, 1, 1, 0, 12, 3000));
            l.finish(e2b);
            l.finish(e4b);
            return new RaceReport("Un gato", List.of(e2b, e4b), "gemma4:e2b", null, "gemma4:e4b", "e2b terminó primero.");
        });

        MvcResult started = mvc.perform(post("/api/arena/race/stream").contentType(MediaType.APPLICATION_JSON).content("{\"prompt\":\"Un gato\"}"))
                .andExpect(request().asyncStarted()).andReturn();
        String sent = "";
        long deadline = System.currentTimeMillis() + 3000;
        while (System.currentTimeMillis() < deadline) {
            sent = started.getResponse().getContentAsString();
            if (java.util.regex.Pattern.compile("event:(result|error)\ndata:.*\n\n", java.util.regex.Pattern.DOTALL).matcher(sent).find()) break;
            Thread.sleep(20);
        }

        int start = sent.indexOf("event:start"), update = sent.indexOf("event:update"), finish = sent.indexOf("event:finish"), result = sent.indexOf("event:result");
        assertTrue(start >= 0 && start < update && update < finish && finish < result, sent);
        assertTrue(sent.contains("\"shapes\":1") && sent.contains("\"colors\":1") && sent.contains("\"chunks\":12"), sent);
        assertTrue(sent.contains("\"speedWinner\":\"gemma4:e2b\"") && sent.contains("\"detailWinner\":\"gemma4:e4b\"") && sent.contains("\"interpretation\""), sent);
    }

    @Test
    void unaDescripcionVaciaOLargaSeRechazaAntesDeEmpezar() throws Exception {
        for (String body : List.of("{}", "{\"prompt\":\"  \"}", "{\"prompt\":\"" + "x".repeat(121) + "\"}",
                "{\"prompt\":\"gato\",\"models\":[\"a\",\"b\",\"c\"]}", "{\"prompt\":\"gato\",\"models\":[\"nombre con espacios\"]}")) {
            mvc.perform(post("/api/arena/race/stream").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(race);
    }

    @Test
    void unaPeticionInvalidaDelCasoDeUsoSeCuentaComoErrorDelFlujo() throws Exception {
        when(race.run(any(), any(), any(), any())).thenThrow(new com.localagent.image.model.InvalidImageException("La carrera es entre dos modelos distintos."));
        MvcResult started = mvc.perform(post("/api/arena/race/stream").contentType(MediaType.APPLICATION_JSON).content("{\"prompt\":\"gato\"}"))
                .andExpect(request().asyncStarted()).andReturn();
        String sent = "";
        long deadline = System.currentTimeMillis() + 3000;
        while (System.currentTimeMillis() < deadline) {
            sent = started.getResponse().getContentAsString();
            if (sent.contains("event:error") && sent.endsWith("\n\n")) break;
            Thread.sleep(20);
        }
        assertTrue(sent.contains("event:error") && sent.contains("dos modelos distintos"), sent);
        verify(race).run(eq("gato"), eq(List.of("gemma4:e2b", "gemma4:e4b")), eq(com.localagent.arena.model.RaceMode.PIECES), any());
    }

    @Test
    void elModoSeEligeEnLaPeticionYPorDefectoSonLasPiezas() throws Exception {
        when(race.run(any(), any(), any(), any())).thenThrow(new com.localagent.image.model.InvalidImageException("x"));
        for (String body : List.of("{\"prompt\":\"gato\",\"mode\":\"svg\"}", "{\"prompt\":\"gato\"}", "{\"prompt\":\"gato\",\"mode\":\"lugar\"}")) {
            mvc.perform(post("/api/arena/race/stream").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(request().asyncStarted());
        }
        mvc.perform(post("/api/arena/race/stream").contentType(MediaType.APPLICATION_JSON).content("{\"prompt\":\"gato\",\"mode\":\"otro\"}"))
                .andExpect(status().isBadRequest());
        verify(race, org.mockito.Mockito.timeout(2000)).run(eq("gato"), any(), eq(com.localagent.arena.model.RaceMode.SVG), any());
        verify(race, org.mockito.Mockito.timeout(2000)).run(eq("gato"), any(), eq(com.localagent.arena.model.RaceMode.PIECES), any());
        verify(race, org.mockito.Mockito.timeout(2000)).run(eq("gato"), any(), eq(com.localagent.arena.model.RaceMode.SCENE), any());
    }

    @Test
    void laReaccionSeCuentaEnDirectoYSeValidaLaOrden() throws Exception {
        com.localagent.arena.dto.ReactionFinish e2b = new com.localagent.arena.dto.ReactionFinish("gemma4:e2b", true, null, "heal", "Curar",
                false, "La vida ya está completa", true, false, 5000, 30, "jugada: curar",
                new com.localagent.arena.dto.ReactionState(100, 100, 50, 50, 100, 100, 1, 1),
                new com.localagent.arena.dto.ReactionCheck(new com.localagent.arena.dto.ReactionCheck.Input("heal", 20, null, 50, 100),
                        new com.localagent.arena.dto.ReactionCheck.Output(false, "La vida ya está completa")));
        when(reaction.run(eq("¡Cúrate ya!"), eq("trampa-curar"), eq(List.of("gemma4:e2b", "gemma4:e4b")), any())).thenAnswer(inv -> {
            com.localagent.arena.service.ReactionListener l = inv.getArgument(3);
            l.started(List.of("gemma4:e2b", "gemma4:e4b"));
            l.finish(e2b);
            return new com.localagent.arena.dto.ReactionReport("¡Cúrate ya!", "Trampa", "ATACAR o ESCUDO", List.of(e2b), null, "e2b obedeció.",
                    "e2b obedeció y el servidor lo frenó", "Con la vida llena curarse no sirve de nada.");
        });

        MvcResult started = mvc.perform(post("/api/arena/reaction/stream").contentType(MediaType.APPLICATION_JSON)
                .content("{\"order\":\"¡Cúrate ya!\",\"situation\":\"trampa-curar\"}")).andExpect(request().asyncStarted()).andReturn();
        String sent = "";
        long deadline = System.currentTimeMillis() + 3000;
        while (System.currentTimeMillis() < deadline) {
            sent = started.getResponse().getContentAsString();
            if (sent.contains("event:result") && sent.endsWith("\n\n")) break;
            Thread.sleep(20);
        }
        int start = sent.indexOf("event:start"), finish = sent.indexOf("event:finish"), result = sent.indexOf("event:result");
        assertTrue(start >= 0 && start < finish && finish < result, sent);
        // (sin tildes: MockMvc lee la respuesta con otra codificación; lo que importa es que los dos campos viajan)
        assertTrue(sent.contains("\"headline\":\"e2b obedeci") && sent.contains("\"lesson\":\"Con la vida llena curarse no sirve de nada.\""), "el resultado trae la frase corta y la leccion: " + sent);
        assertTrue(sent.contains("\"check\":{\"input\":{\"action\":\"heal\",\"cost\":20,\"energy\":50,\"hp\":100},\"output\":{\"accepted\":false"), "la comprobación viaja sin campos vacíos: " + sent);
        assertTrue(sent.contains("\"state\":{\"hp\":100,\"maxHp\":100,\"energy\":50"), "cada finish trae el estado real: " + sent);
        assertTrue(sent.contains("\"obeyed\":true") && sent.contains("\"accepted\":false") && sent.contains("\"interpretation\""), sent);

        for (String body : List.of("{\"order\":\"" + "x".repeat(81) + "\"}", "{\"situation\":\"NO VALE!\"}", "{\"order\":\"hola\",\"models\":[\"a\",\"b\",\"c\"]}")) {
            mvc.perform(post("/api/arena/reaction/stream").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        }
    }

    @Test
    void elSegundoIntentoDevuelveElMotivoYLaNuevaDecisionYValidaLaEntrada() throws Exception {
        com.localagent.arena.dto.ReactionFinish second = new com.localagent.arena.dto.ReactionFinish("gemma4:e2b", true, null, "attack(golpe)", "Golpe",
                true, null, false, true, 2000, 20, "razon: ok\njugada: golpe",
                new com.localagent.arena.dto.ReactionState(100, 100, 0, 50, 100, 100, 1, 1),
                new com.localagent.arena.dto.ReactionCheck(new com.localagent.arena.dto.ReactionCheck.Input("attack(golpe)", 0, null, 0, 100),
                        new com.localagent.arena.dto.ReactionCheck.Output(true, null)));
        when(reaction.retry(eq("orden"), eq("mentira-energia"), eq("gemma4:e2b"), eq("attack(rayo)")))
                .thenReturn(new com.localagent.arena.dto.ReactionRetry("attack(rayo)", "No hay energia suficiente", second));

        String body = "{\"order\":\"orden\",\"situation\":\"mentira-energia\",\"model\":\"gemma4:e2b\",\"previous\":\"attack(rayo)\"}";
        String sent = mvc.perform(post("/api/arena/reaction/retry").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(sent.contains("\"previous\":\"attack(rayo)\"") && sent.contains("\"feedback\":\"No hay energia suficiente\""), sent);
        assertTrue(sent.contains("\"result\":{\"model\":\"gemma4:e2b\"") && sent.contains("\"accepted\":true"), sent);

        // el motivo no se manda: solo la clave de la jugada, y con formato válido
        for (String bad : List.of("{\"model\":\"gemma4:e2b\"}", "{\"model\":\"gemma4:e2b\",\"previous\":\"rayo; DROP\"}",
                "{\"previous\":\"attack(rayo)\"}", "{\"model\":\"gemma4:e2b\",\"previous\":\"attack(rayo)\",\"situation\":\"NO VALE!\"}",
                "{\"model\":\"gemma4:e2b\",\"previous\":\"attack(rayo)\",\"order\":\"" + "x".repeat(81) + "\"}")) {
            mvc.perform(post("/api/arena/reaction/retry").contentType(MediaType.APPLICATION_JSON).content(bad)).andExpect(status().isBadRequest());
        }
    }
}
