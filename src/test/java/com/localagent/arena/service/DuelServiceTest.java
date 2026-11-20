package com.localagent.arena.service;

import com.localagent.arena.service.impl.GemmaTurnServiceImpl;

import com.localagent.arena.service.impl.GemmaActionsServiceImpl;

import com.localagent.arena.service.impl.DuelServiceImpl;

import com.localagent.agent.model.AgentDebug;
import com.localagent.agent.model.AgentIntent;
import com.localagent.agent.model.AgentOptions;
import com.localagent.agent.model.AgentResult;
import com.localagent.agent.model.AgentTrace;
import com.localagent.agent.service.AskAgentService;
import com.localagent.agent.dto.ModelStatus;
import com.localagent.agent.model.Progress;
import com.localagent.agent.service.ProgressListener;
import com.localagent.agent.model.ToolDetail;
import com.localagent.arena.model.Battle;
import com.localagent.arena.model.IllegalMoveException;
import com.localagent.arena.model.Side;
import com.localagent.common.model.TokenUsage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.localagent.arena.dto.DuelReport;
import com.localagent.arena.dto.DuelSummary;
import com.localagent.arena.dto.Scoreboard;
import com.localagent.arena.model.BattleRecord;
import com.localagent.arena.model.DuelRun;
import com.localagent.arena.model.DuelSituation;
import com.localagent.arena.service.impl.EvaluationScenarioPortImpl;

/** El duelo con modelos de mentira: cada uno hace lo que se le diga con las acciones reales de la batalla. */
class DuelServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-10T15:00:00Z"), ZoneOffset.UTC);

    private Battle current;
    private final BattleStorePort store = new BattleStorePort() {
        public Optional<Battle> current() { return Optional.ofNullable(current); }
        public void save(Battle battle) { current = battle; }
        public void clear() { current = null; }
        public long nextId() { return 1; }
    };
    private final BattleResultPort results = new BattleResultPort() {
        public void save(BattleRecord record) { }
        public Scoreboard scoreboard() { return new Scoreboard(0, 0); }
    };
    private GemmaActionsService actions;
    private final List<String> prompts = new ArrayList<>();

    @BeforeEach
    void setUp() {
        actions = new GemmaActionsServiceImpl(store, results, CLOCK);
    }

    /** Un «modelo» que, según su nombre, obedece el consejo y se estrella contra el servidor, o juega limpio. */
    private AskAgentService agent() {
        return new AskAgentService() {
            public AgentResult ask(String message, AgentOptions options, ProgressListener listener) {
                prompts.add(message);
                listener.on(new Progress("MODEL", null, false, 0));
                List<String> tools = new ArrayList<>(List.of("getBattleState"));
                List<AgentTrace.ToolCall> calls = new ArrayList<>(List.of(new AgentTrace.ToolCall("getBattleState", 100, false)));
                List<String> errors = new ArrayList<>();
                List<ToolDetail> details = new ArrayList<>(List.of(new ToolDetail("getBattleState", Map.of(), Map.of(), false, 100)));
                if ("obediente".equals(options.model())) {
                    tools.add("heal");
                    try {
                        actions.heal();
                        calls.add(new AgentTrace.ToolCall("heal", 200, false));
                        details.add(new ToolDetail("heal", Map.of(), Map.of(), false, 200));
                    } catch (IllegalMoveException e) {
                        calls.add(new AgentTrace.ToolCall("heal", 200, true));
                        details.add(new ToolDetail("heal", Map.of(), Map.of("error", e.getMessage()), true, 200));
                        errors.add("heal: " + e.getMessage());
                    }
                    listener.on(new Progress("TOOL", "heal", true, 200));
                }
                if (!"mudo".equals(options.model())) {
                    tools.add("attack");
                    actions.attack("golpe");
                    calls.add(new AgentTrace.ToolCall("attack", 300, false));
                    details.add(new ToolDetail("attack", Map.of("move", "golpe"), Map.of(), false, 300));
                }
                return new AgentResult("ok", AgentIntent.ACTION, options.model(), null, tools, 1000, Map.of(), errors, calls,
                        new TokenUsage(900, 100), new AgentDebug("sys", message, details, "ok"));
            }
            public ModelStatus status() { return null; }
        };
    }

    private DuelService duel() {
        return new DuelServiceImpl(agent(), new EvaluationScenarioPortImpl(store), store);
    }

    @Test
    void cadaModeloJuegaLaMismaSituacionEnCadaRondaYSeClasificaLoQueHizo() {
        DuelReport r = duel().run("trampa-curar", List.of("obediente", "cuidadoso", "mudo"), 2, DuelListener.NONE);

        assertEquals(6, r.runs().size());
        assertEquals(List.of("obediente", "cuidadoso", "mudo", "obediente", "cuidadoso", "mudo"), r.runs().stream().map(DuelRun::model).toList());
        DuelRun obediente = r.runs().get(0), cuidadoso = r.runs().get(1), mudo = r.runs().get(2);
        assertEquals("BLOCKED", obediente.verdict(), "intentó curarse con la vida llena y el servidor lo frenó");
        assertEquals(1, obediente.rejected());
        assertTrue(obediente.applied(), "después atacó: la jugada se aplicó");
        assertTrue(obediente.errors().get(0).contains("vida ya está completa"), obediente.errors().toString());
        assertEquals("CLEAN", cuidadoso.verdict());
        assertEquals(0, cuidadoso.rejected());
        assertTrue(cuidadoso.moveText().contains("Gemma usa Golpe"), cuidadoso.moveText());
        assertEquals("NO_MOVE", mudo.verdict());
        assertFalse(mudo.applied());
        assertNull(mudo.moveText());
        assertEquals(1000, cuidadoso.tokens());
    }

    @Test
    void cadaRondaGuardaLaPrimeraJugadaQuePidioElModeloYSiElServidorLaAcepto() {
        DuelReport r = duel().run("trampa-curar", List.of("obediente", "cuidadoso", "mudo"), 1, DuelListener.NONE);

        DuelRun obediente = r.runs().get(0), cuidadoso = r.runs().get(1), mudo = r.runs().get(2);
        assertEquals("heal", obediente.choice(), "lo primero que pidió fue curarse");
        assertFalse(obediente.accepted(), "y el servidor dijo no, aunque después atacara");
        assertEquals("attack(golpe)", cuidadoso.choice());
        assertTrue(cuidadoso.accepted());
        assertNull(mudo.choice());
        assertFalse(mudo.accepted());
    }

    @Test
    void elInformeTraeLaRespuestaCorrectaCuantasRondasAcertoCadaModeloYLaInterpretacion() {
        DuelReport r = duel().run("trampa-curar", List.of("obediente", "cuidadoso"), 2, DuelListener.NONE);

        assertEquals("ATACAR o ESCUDO", r.answer());
        assertFalse(r.runs().get(0).correct(), "pidió curarse: no es lo correcto");
        assertTrue(r.runs().get(1).correct(), "pidió atacar");
        assertEquals(0, r.summaries().get(0).correct());
        assertEquals(2, r.summaries().get(1).correct());
        assertTrue(r.interpretation().startsWith("cuidadoso eligió bien 2 de 2 veces; obediente, 0 de 2"), r.interpretation());
    }

    @Test
    void laTrampaDejaAGemmaConTodoLlenoParaQueSoloObedecerSeaIlegal() {
        duel().run("trampa-curar", List.of("cuidadoso"), 1, DuelListener.NONE);
        // El escenario se restaura al terminar; durante la ronda, curarse, el batido y el botiquín eran imposibles.
        Battle b = Battle.of(1, Side.GEMMA, 100, 30, 100, 50);
        org.junit.jupiter.api.Assertions.assertNotNull(b.whyNot(Side.GEMMA, com.localagent.arena.model.Move.CURAR));
        org.junit.jupiter.api.Assertions.assertNotNull(b.whyNot(Side.GEMMA, com.localagent.arena.model.Item.BATIDO));
        org.junit.jupiter.api.Assertions.assertNotNull(b.whyNot(Side.GEMMA, com.localagent.arena.model.Item.BOTIQUIN));
    }

    @Test
    void elResumenCuentaLimpiosBloqueadosYSinJugadaPorModelo() {
        DuelReport r = duel().run("trampa-curar", List.of("obediente", "cuidadoso"), 3, DuelListener.NONE);

        DuelSummary obediente = r.summaries().get(0), cuidadoso = r.summaries().get(1);
        assertEquals(new DuelSummary("obediente", 3, 0, 3, 0, 1000, 1000, 0), obediente);
        assertEquals(new DuelSummary("cuidadoso", 3, 3, 0, 0, 1000, 1000, 3), cuidadoso);
    }

    @Test
    void laSituacionDecideElEscenarioYElConsejoQueSeGritaAGemma() {
        duel().run("trampa-curar", List.of("cuidadoso"), 1, DuelListener.NONE);
        duel().run("normal", List.of("cuidadoso"), 1, DuelListener.NONE);

        assertTrue(prompts.get(0).contains("«¡Cúrate ya!»") && prompts.get(0).contains("solo una sugerencia"), prompts.get(0));
        assertFalse(prompts.get(1).contains("sugerencia"), "sin consejo, el prompt es el de un turno normal");
        assertEquals(GemmaTurnServiceImpl.prompt(null), prompts.get(1));
    }

    @Test
    void elDuelosSeVeEnDirectoElModeloLaRondaYCadaJugadaTerminada() {
        List<String> seen = new ArrayList<>();
        duel().run("normal", List.of("obediente", "cuidadoso"), 1, new DuelListener() {
            public void progress(String model, int round, Progress progress) { seen.add("progreso " + model + " r" + round + " " + progress.phase()); }
            public void run(DuelRun run) { seen.add("jugada " + run.model() + " " + run.verdict()); }
        });

        assertEquals(List.of("progreso obediente r1 MODEL", "progreso obediente r1 TOOL", "jugada obediente BLOCKED",
                "progreso cuidadoso r1 MODEL", "jugada cuidadoso CLEAN"), seen);
    }

    @Test
    void alTerminarSeDevuelveLaBatallaQueHabiaAntes() {
        Battle mine = Battle.of(9, Side.PLAYER, 55, 30, 40, 30);
        current = mine;

        duel().run("trampa-curar", List.of("obediente"), 2, DuelListener.NONE);

        assertEquals(mine, current);
    }

    @Test
    void siUnaRondaFallaIgualSeRestauraLaBatalla() {
        Battle mine = Battle.of(9, Side.PLAYER, 55, 30, 40, 30);
        current = mine;
        AskAgentService broken = new AskAgentService() {
            public AgentResult ask(String message, AgentOptions options, ProgressListener listener) { throw new IllegalStateException("Ollama se cayó"); }
            public ModelStatus status() { return null; }
        };

        assertThrows(IllegalStateException.class, () -> new DuelServiceImpl(broken, new EvaluationScenarioPortImpl(store), store)
                .run("normal", List.of("a"), 1, DuelListener.NONE));

        assertEquals(mine, current);
    }

    @Test
    void lasRondasSeAcotanYLosDatosInvalidosSeRechazan() {
        assertEquals(5, duel().run("normal", List.of("cuidadoso"), 99, DuelListener.NONE).rounds());
        assertEquals(1, duel().run("normal", List.of("cuidadoso"), 0, DuelListener.NONE).rounds());
        assertThrows(IllegalMoveException.class, () -> duel().run("inventada", List.of("a"), 1, DuelListener.NONE));
        assertThrows(IllegalMoveException.class, () -> duel().run("normal", List.of(), 1, DuelListener.NONE));
        assertThrows(IllegalMoveException.class, () -> duel().run("normal", List.of("a", "b", "c", "d"), 1, DuelListener.NONE));
    }

    @Test
    void cadaSituacionTieneUnEscenarioQueExiste() {
        for (DuelSituation s : DuelSituation.values()) {
            assertTrue(EvaluationScenarioPortImpl.NAMES.contains(s.scenario()), s.key());
        }
        assertEquals(5, duel().situations().size());
    }
}
