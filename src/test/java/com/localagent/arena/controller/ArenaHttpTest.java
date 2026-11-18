package com.localagent.arena.controller;

import com.localagent.agent.service.AgentIntent;
import com.localagent.agent.service.AgentResult;
import com.localagent.agent.service.AskAgentUseCase;
import com.localagent.agent.service.EvaluateAgentUseCase;
import com.localagent.agent.service.Progress;
import com.localagent.agent.service.ProgressListener;
import com.localagent.arena.model.BattleNotFoundException;
import com.localagent.arena.model.IllegalMoveException;
import com.localagent.arena.service.BattleSummary;
import com.localagent.arena.service.BattleSummaryUseCase;
import com.localagent.arena.service.BattleUseCase;
import com.localagent.arena.service.BattleView;
import com.localagent.arena.service.FighterView;
import com.localagent.arena.service.GemmaTurn;
import com.localagent.arena.service.GemmaTurnUseCase;
import com.localagent.arena.service.Scoreboard;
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
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** El contrato HTTP de la Arena: códigos, cuerpos y el flujo en directo del turno de Gemma. */
@WebMvcTest
@Import({JsonConfig.class, com.localagent.common.controller.SseRunner.class})
class ArenaHttpTest {

    @Autowired MockMvc mvc;
    @MockitoBean com.localagent.arena.service.ReactionUseCase reaction;
    @MockitoBean BattleUseCase battles;
    @MockitoBean GemmaTurnUseCase gemmaTurn;
    @MockitoBean BattleSummaryUseCase summaries;
    @MockitoBean com.localagent.arena.service.DuelUseCase duel;
    @MockitoBean com.localagent.arena.service.BenchmarkUseCase benchmarks;
    @MockitoBean com.localagent.arena.service.RaceUseCase race;
    @MockitoBean com.localagent.arena.service.ToolCatalogPort toolCatalog;
    @MockitoBean CostEstimator costEstimator;
    @MockitoBean AskAgentUseCase askAgent;
    @MockitoBean EvaluateAgentUseCase evaluateAgent;
    @MockitoBean com.localagent.image.service.CreateImageUseCase createImage;
    @MockitoBean com.localagent.image.service.ImageJobUseCase imageJobs;
    @MockitoBean com.localagent.voice.service.TranscribeAudioUseCase transcribeAudio;

    private static BattleView view(String turn, int playerHp, int gemmaHp) {
        return new BattleView(1, "IN_PROGRESS", turn, 1, new FighterView("Tú", playerHp, 100, 30, 50, false, java.util.Map.of()),
                new FighterView("Gemma", gemmaHp, 100, 30, 50, false, java.util.Map.of()), List.of(), List.of(), List.of(), null,
                new com.localagent.arena.service.WeatherView("despejado", "Despejado", "sin cambios en las reglas"));
    }

    private static AgentResult agentResult() {
        return new AgentResult("¡Toma!", AgentIntent.ACTION, "gemma4:e2b", null, List.of("getBattleState", "attack"), 9000,
                Map.of(), List.of());
    }

    @Test
    void empezarUnaBatallaDevuelve201ConLaVistaCompleta() throws Exception {
        when(battles.start()).thenReturn(view("PLAYER", 100, 100));
        mvc.perform(post("/api/arena/battles"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.turn").value("PLAYER"))
                .andExpect(jsonPath("$.player.hp").value(100))
                .andExpect(jsonPath("$.gemma.name").value("Gemma"));
    }

    @Test
    void sinBatallaEnCursoEsUn404ConSuCodigo() throws Exception {
        when(battles.current()).thenThrow(new BattleNotFoundException());
        mvc.perform(get("/api/arena/battles/current"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("BATTLE_NOT_FOUND"));
    }

    @Test
    void unaJugadaIlegalEsUn422ConLaRazonDelServidor() throws Exception {
        when(battles.playerMove("curar")).thenThrow(new IllegalMoveException("La vida ya está completa (100/100): curar no sirve de nada"));
        mvc.perform(post("/api/arena/battles/current/player-move").contentType(MediaType.APPLICATION_JSON).content("{\"move\":\"curar\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error").value("BUSINESS_RULE_VIOLATION"))
                .andExpect(jsonPath("$.message").value("La vida ya está completa (100/100): curar no sirve de nada"));
    }

    @Test
    void laJugadaSeValidaAntesDeLlegarAlCasoDeUso() throws Exception {
        mvc.perform(post("/api/arena/battles/current/player-move").contentType(MediaType.APPLICATION_JSON).content("{\"move\":\"  \"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
        mvc.perform(post("/api/arena/battles/current/player-move").contentType(MediaType.APPLICATION_JSON).content("{\"move\":\"" + "a".repeat(17) + "\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(battles);
    }

    @Test
    void elTurnoDeGemmaTraeLaBatallaYLoQueHizoElAgente() throws Exception {
        when(gemmaTurn.play(eq("¡Cúrate!"), any(), any())).thenReturn(new GemmaTurn(view("PLAYER", 85, 100), agentResult(), false));
        mvc.perform(post("/api/arena/battles/current/gemma-turn").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"¡Cúrate!\",\"thinking\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.battle.player.hp").value(85))
                .andExpect(jsonPath("$.skipped").value(false))
                .andExpect(jsonPath("$.agent.toolsUsed[1]").value("attack"))
                .andExpect(jsonPath("$.agent.intent").value("ACTION"));
    }

    @Test
    void elTurnoDeGemmaAceptaUnCuerpoVacio() throws Exception {
        when(gemmaTurn.play(any(), any(), any())).thenReturn(new GemmaTurn(view("PLAYER", 100, 100), agentResult(), true));
        mvc.perform(post("/api/arena/battles/current/gemma-turn"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.skipped").value(true));
    }

    @Test
    void elMensajeParaGemmaTieneUnLargoAcotado() throws Exception {
        mvc.perform(post("/api/arena/battles/current/gemma-turn").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"" + "a".repeat(201) + "\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(gemmaTurn);
    }

    @Test
    void elFlujoEnDirectoMuestraCadaAvanceYAlFinalElResultado() throws Exception {
        when(gemmaTurn.play(any(), any(), any())).thenAnswer(call -> {
            ProgressListener listener = call.getArgument(2);
            listener.on(new Progress("MODEL", null, false, 0));
            listener.on(new Progress("TOOL", "getBattleState", false, 3100));
            return new GemmaTurn(view("PLAYER", 85, 100), agentResult(), false);
        });

        MvcResult started = mvc.perform(post("/api/arena/battles/current/gemma-turn/stream").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(request().asyncStarted()).andReturn();
        String sent = "";
        long deadline = System.currentTimeMillis() + 3000;
        while (System.currentTimeMillis() < deadline) {
            sent = started.getResponse().getContentAsString();
            if (java.util.regex.Pattern.compile("event:(result|error)\ndata:.*\n\n", java.util.regex.Pattern.DOTALL).matcher(sent).find()) break;
            Thread.sleep(20);
        }

        int modelo = sent.indexOf("event:progress"), herramienta = sent.indexOf("\"detail\":\"getBattleState\""), fin = sent.indexOf("event:result");
        assertTrue(modelo >= 0 && modelo < herramienta && herramienta < fin, sent);
        assertTrue(sent.contains("\"battle\"") && sent.contains("\"toolsUsed\""), sent);
    }

    @Test
    void unErrorDentroDelFlujoLlegaComoEventoConSuEstado() throws Exception {
        when(gemmaTurn.play(any(), any(), any())).thenThrow(new IllegalMoveException("Todavía no es el turno de Gemma: juega tú primero"));

        MvcResult started = mvc.perform(post("/api/arena/battles/current/gemma-turn/stream").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(request().asyncStarted()).andReturn();
        String sent = "";
        long deadline = System.currentTimeMillis() + 3000;
        while (System.currentTimeMillis() < deadline) {
            sent = started.getResponse().getContentAsString();
            if (sent.contains("event:error") && sent.endsWith("\n\n")) break;
            Thread.sleep(20);
        }

        assertTrue(sent.contains("event:error") && sent.contains("\"status\":422") && sent.contains("BUSINESS_RULE_VIOLATION"), sent);
    }

    @Test
    void elResumenEstructuradoYElMarcadorTienenSuContrato() throws Exception {
        when(summaries.summarize(any())).thenReturn(new BattleSummary("Tú", 8, "rayo", "El rayo del turno 5", "Cúrate antes", "Tú", true, "gemma4:e2b", 4200, null));
        mvc.perform(post("/api/arena/battles/current/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.winner").value("Tú"))
                .andExpect(jsonPath("$.winnerVerified").value(true))
                .andExpect(jsonPath("$.bestMove").value("rayo"));

        when(battles.scoreboard()).thenReturn(new Scoreboard(2, 3));
        mvc.perform(get("/api/arena/scoreboard"))
                .andExpect(jsonPath("$.playerWins").value(2)).andExpect(jsonPath("$.gemmaWins").value(3));
    }
}
