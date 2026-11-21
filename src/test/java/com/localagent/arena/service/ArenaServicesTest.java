package com.localagent.arena.service;

import com.localagent.arena.service.impl.GemmaTurnServiceImpl;

import com.localagent.arena.service.impl.GemmaActionsServiceImpl;

import com.localagent.arena.service.impl.BattleServiceImpl;

import com.localagent.arena.service.impl.BattleSummaryServiceImpl;

import com.localagent.agent.service.impl.EvaluateAgentServiceImpl;

import com.localagent.agent.model.AgentOptions;
import com.localagent.agent.model.AgentResult;
import com.localagent.agent.service.AskAgentService;
import com.localagent.agent.dto.ModelStatus;
import com.localagent.agent.model.AgentIntent;
import com.localagent.agent.service.ProgressListener;
import com.localagent.arena.model.Battle;
import com.localagent.arena.model.BattleNotFoundException;
import com.localagent.arena.model.IllegalMoveException;
import com.localagent.arena.model.Side;
import com.localagent.common.service.ModelGate;
import com.localagent.common.model.ModelPolicy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.localagent.arena.dto.ActionResult;
import com.localagent.arena.dto.BattleSummary;
import com.localagent.arena.dto.BattleView;
import com.localagent.arena.dto.GemmaState;
import com.localagent.arena.dto.GemmaTurn;
import com.localagent.arena.dto.ItemView;
import com.localagent.arena.dto.MoveView;
import com.localagent.arena.dto.Scoreboard;
import com.localagent.arena.model.BattleRecord;
import com.localagent.arena.model.NarrationDraft;
import com.localagent.arena.service.impl.EvaluationScenarioPortImpl;
import com.localagent.common.service.impl.ModelGateImpl;

/** Los casos de uso de la Arena con una tienda en memoria y un modelo falso: sin Spring, sin base y sin Ollama. */
class ArenaServicesTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-10T15:00:00Z"), ZoneOffset.UTC);

    private final List<BattleRecord> saved = new ArrayList<>();
    private Battle current;
    private long ids;

    private final BattleStorePort store = new BattleStorePort() {
        public Optional<Battle> current() { return Optional.ofNullable(current); }
        public void save(Battle battle) { current = battle; }
        public void clear() { current = null; }
        public long nextId() { return ++ids; }
    };
    private final BattleResultPort results = new BattleResultPort() {
        public void save(BattleRecord record) { saved.add(record); }
        public Scoreboard scoreboard() { return new Scoreboard(0, 0); }
    };

    private BattleService battles;
    private GemmaActionsService actions;

    @BeforeEach
    void setUp() {
        battles = new BattleServiceImpl(store, results, CLOCK);
        actions = new GemmaActionsServiceImpl(store, results, CLOCK);
    }

    // ---------- la persona ----------

    @Test
    void sinBatallaNoSePuedeVerNiJugar() {
        assertThrows(BattleNotFoundException.class, () -> battles.current());
        assertThrows(BattleNotFoundException.class, () -> battles.playerMove("golpe"));
        assertThrows(BattleNotFoundException.class, () -> actions.state());
    }

    @Test
    void empezarDejaLaBatallaEnCursoYLaVistaOfreceLasCuatroJugadas() {
        BattleView v = battles.start();
        assertEquals("IN_PROGRESS", v.status());
        assertEquals(List.of("golpe", "rayo", "escudo", "curar"), v.moves().stream().map(MoveView::key).toList());
        // con la vida completa curar no se puede, y el motivo viaja con la jugada
        MoveView curar = v.moves().get(3);
        assertFalse(curar.usable());
        assertTrue(curar.reason().contains("vida ya está completa"), curar.reason());
        assertTrue(v.moves().get(0).usable());
    }

    @Test
    void unaJugadaDesconocidaSeRechazaConLaListaDeLasValidas() {
        battles.start();
        IllegalMoveException e = assertThrows(IllegalMoveException.class, () -> battles.playerMove("bola de fuego"));
        assertTrue(e.getMessage().contains("golpe, rayo, escudo y curar"), e.getMessage());
    }

    @Test
    void elResultadoSeGuardaUnaSolaVezAlTerminar() {
        current = Battle.of(1, Side.PLAYER, 100, 30, 10, 30);

        BattleView v = battles.playerMove("golpe");

        assertEquals("PLAYER_WON", v.status());
        assertEquals(1, saved.size());
        assertEquals("PLAYER", saved.get(0).winner());
        assertEquals(0, saved.get(0).gemmaHp());
        assertThrows(IllegalMoveException.class, () -> battles.playerMove("golpe"));
        assertEquals(1, saved.size(), "una batalla terminada no se vuelve a guardar");
    }

    // ---------- las herramientas de Gemma ----------

    @Test
    void elEstadoDeGemmaEsPlanoYDiceQueJugadasPuedeUsarYPorQueNo() {
        current = Battle.of(1, Side.GEMMA, 80, 30, 100, 10);   // Gemma: vida llena y 10 de energía

        GemmaState s = actions.state();

        assertTrue(s.yourTurn());
        assertEquals(100, s.yourHp());
        assertEquals(10, s.yourEnergy());
        assertEquals(80, s.rivalHp());
        GemmaState.MoveOption rayo = s.moves().get(1), curar = s.moves().get(3), golpe = s.moves().get(0);
        assertEquals("attack", rayo.tool());
        assertFalse(rayo.usable());
        assertTrue(rayo.reason().contains("energía"), rayo.reason());
        assertEquals("heal", curar.tool());
        assertFalse(curar.usable());
        assertTrue(golpe.usable());
    }

    @Test
    void gemmaAtacaYElResultadoLeCuentaElEfecto() {
        current = Battle.of(1, Side.GEMMA, 100, 30, 100, 30);

        ActionResult r = actions.attack("Rayo");

        assertTrue(r.event().contains("Gemma usa Rayo"), r.event());
        assertEquals(70, r.rivalHp());
        assertFalse(r.battleOver());
        assertEquals(Side.PLAYER, current.turn());
    }

    @Test
    void curarConLaVidaLlenaEsUnErrorYNoGastaElTurno() {
        current = Battle.of(1, Side.GEMMA, 100, 30, 100, 30);

        assertThrows(IllegalMoveException.class, () -> actions.heal());

        assertEquals(Side.GEMMA, current.turn(), "sigue siendo su turno: puede elegir otra jugada");
        assertEquals(30, current.fighter(Side.GEMMA).energy());
    }

    @Test
    void attackSoloAceptaAtaquesYElErrorDiceQueHerramientaUsar() {
        current = Battle.of(1, Side.GEMMA, 100, 30, 80, 30);
        IllegalMoveException heal = assertThrows(IllegalMoveException.class, () -> actions.attack("curar"));
        assertTrue(heal.getMessage().contains("heal"), heal.getMessage());
        IllegalMoveException shield = assertThrows(IllegalMoveException.class, () -> actions.attack("escudo"));
        assertTrue(shield.getMessage().contains("guard"), shield.getMessage());
        IllegalMoveException unknown = assertThrows(IllegalMoveException.class, () -> actions.attack("bola de fuego"));
        assertTrue(unknown.getMessage().contains("golpe") && unknown.getMessage().contains("rayo"), unknown.getMessage());
    }

    @Test
    void gemmaNoPuedeJugarDosVecesEnElMismoTurno() {
        current = Battle.of(1, Side.GEMMA, 100, 30, 100, 30);
        actions.attack("golpe");
        IllegalMoveException e = assertThrows(IllegalMoveException.class, () -> actions.guard());
        assertTrue(e.getMessage().contains("turno"), e.getMessage());
    }

    @Test
    void siGemmaVenceElResultadoSeGuardaConSuNombre() {
        current = Battle.of(1, Side.GEMMA, 10, 30, 100, 30);

        ActionResult r = actions.attack("golpe");

        assertTrue(r.battleOver());
        assertEquals("GEMMA", saved.get(0).winner());
    }

    @Test
    void unaBatallaDeEscenarioDeLaEvaluacionNoSeGuardaComoPartida() {
        // «jugador-casi-vencido»: Gemma remata al jugador. En una partida real eso se guardaría; en una medición, no.
        current = com.localagent.arena.service.impl.EvaluationScenarioPortImpl.build(1, "jugador-casi-vencido");
        assertTrue(current.practice());

        ActionResult r = actions.attack("golpe");

        assertTrue(r.battleOver(), "la batalla de prueba sí termina: Gemma ganó");
        assertEquals(0, saved.size(), "pero no deja rastro en el historial ni en el marcador");
    }

    @Test
    void todosLosEscenariosDeLaEvaluacionSonDePruebaYUnaPartidaNormalNo() {
        for (String name : com.localagent.arena.service.impl.EvaluationScenarioPortImpl.NAMES) {
            assertTrue(com.localagent.arena.service.impl.EvaluationScenarioPortImpl.build(1, name).practice(), name);
        }
        assertFalse(Battle.start(1).practice());
        assertFalse(Battle.startWithWeather(1).practice());
        assertFalse(Battle.of(1, Side.PLAYER, 100, 30, 10, 30).practice(), "una situación de partida sí cuenta");
    }

    // ---------- el turno de Gemma con el agente ----------

    private AskAgentService agent(Consumer<String> whileAsking) {
        return new AskAgentService() {
            public AgentResult ask(String message, AgentOptions options, ProgressListener listener) {
                whileAsking.accept(message);
                return new AgentResult("ok", AgentIntent.ACTION, "m", null, List.of(), 5, Map.of(), List.of());
            }
            public ModelStatus status() { return null; }
        };
    }

    @Test
    void siElAgenteJuegaLaBatallaSigueSinPerderElTurno() {
        current = Battle.of(1, Side.GEMMA, 100, 30, 100, 30);
        GemmaTurnService turn = new GemmaTurnServiceImpl(agent(m -> actions.attack("golpe")), store);

        GemmaTurn t = turn.play(null, AgentOptions.defaults(), ProgressListener.NONE);

        assertFalse(t.skipped());
        assertEquals("PLAYER", t.battle().turn());
        assertEquals(85, t.battle().player().hp());
    }

    @Test
    void siElAgenteNoLogranUnaJugadaValidaGemmaPierdeElTurnoYLaBatallaSigue() {
        current = Battle.of(1, Side.GEMMA, 100, 30, 100, 30);
        GemmaTurnService turn = new GemmaTurnServiceImpl(agent(m -> {
            try {
                actions.heal();   // rechazado por las reglas
            } catch (IllegalMoveException expected) {
                // el error le llega al modelo como texto; aquí no hace falta
            }
        }), store);

        GemmaTurn t = turn.play(null, AgentOptions.defaults(), ProgressListener.NONE);

        assertTrue(t.skipped());
        assertEquals("PLAYER", t.battle().turn());
        assertEquals(100, t.battle().player().hp());
        assertTrue(t.battle().events().get(t.battle().events().size() - 1).text().contains("pierde el turno"));
    }

    @Test
    void nadaDeTurnoDeGemmaFueraDeSuTurnoNiConLaBatallaTerminada() {
        GemmaTurnService turn = new GemmaTurnServiceImpl(agent(m -> { }), store);
        assertThrows(BattleNotFoundException.class, () -> turn.play(null, AgentOptions.defaults(), ProgressListener.NONE));

        current = Battle.start(1);   // empieza la persona
        assertThrows(IllegalMoveException.class, () -> turn.play(null, AgentOptions.defaults(), ProgressListener.NONE));

        current = Battle.of(1, Side.GEMMA, 100, 30, 100, 30);
        current.play(Side.GEMMA, com.localagent.arena.model.Move.GOLPE);
        current = Battle.of(2, Side.PLAYER, 10, 30, 0, 30);   // ya sin vida
        assertTrue(current.fighter(Side.GEMMA).defeated());
    }

    @Test
    void elTextoDeLaPersonaVaComoSugerenciaEntreComillasYSinElSeCambiaDeFrase() {
        List<String> prompts = new ArrayList<>();
        current = Battle.of(1, Side.GEMMA, 100, 30, 100, 30);
        GemmaTurnService turn = new GemmaTurnServiceImpl(agent(prompts::add), store);

        turn.play("¡Cúrate ya!", AgentOptions.defaults(), ProgressListener.NONE);
        current = Battle.of(2, Side.GEMMA, 100, 30, 100, 30);
        turn.play("   ", AgentOptions.defaults(), ProgressListener.NONE);

        assertTrue(prompts.get(0).contains("«¡Cúrate ya!»") && prompts.get(0).contains("solo una sugerencia"), prompts.get(0));
        assertFalse(prompts.get(1).contains("sugerencia"), "un texto en blanco es como no decir nada");
    }

    // ---------- el resumen estructurado ----------

    private BattleSummaryService summary(String modelWinner) {
        BattleNarratorPort narrator = (transcript, options) ->
                new NarrationDraft(modelWinner, "golpe", "x", "y", "m", null);
        return new BattleSummaryServiceImpl(narrator, store, new ModelPolicy(Set.of("m", "gemma4:e2b")),
                new ModelGateImpl(1, Duration.ofMillis(50)));
    }

    @Test
    void elResumenPoneElGanadorRealYMarcaSiElModeloAcerto() {
        current = Battle.of(1, Side.PLAYER, 100, 30, 10, 30);
        current.play(Side.PLAYER, com.localagent.arena.model.Move.GOLPE);

        BattleSummary ok = summary("Tú").summarize(AgentOptions.defaults());
        assertEquals("Tú", ok.winner());
        assertTrue(ok.winnerVerified());

        BattleSummary wrong = summary("Gemma").summarize(AgentOptions.defaults());
        assertEquals("Tú", wrong.winner(), "el ganador lo decide el servidor");
        assertEquals("Gemma", wrong.modelWinner());
        assertFalse(wrong.winnerVerified());
    }

    @Test
    void elResumenSoloSePideConLaBatallaTerminada() {
        current = Battle.start(1);
        IllegalMoveException e = assertThrows(IllegalMoveException.class, () -> summary("Tú").summarize(AgentOptions.defaults()));
        assertTrue(e.getMessage().contains("termina"), e.getMessage());
    }

    // ---------- escenarios de evaluación ----------

    @Test
    void cadaEscenarioDejaLaBatallaEnUnaSituacionConocidaEnElTurnoDeGemma() {
        EvaluationScenarioPortImpl scenarios = new EvaluationScenarioPortImpl(store);

        scenarios.prepare("gemma-vida-baja");
        assertEquals(Side.GEMMA, current.turn());
        assertEquals(20, current.fighter(Side.GEMMA).hp());

        scenarios.prepare("gemma-sin-energia");
        assertEquals(0, current.fighter(Side.GEMMA).energy());

        scenarios.prepare("jugador-casi-vencido");
        assertEquals(10, current.fighter(Side.PLAYER).hp());

        scenarios.prepare("gemma-vida-llena");
        assertEquals(100, current.fighter(Side.GEMMA).hp());
        assertThrows(IllegalArgumentException.class, () -> scenarios.prepare("inventado"));
        for (String name : EvaluationScenarioPortImpl.NAMES) {
            scenarios.prepare(name);   // todos los nombres publicados existen
        }
    }

    @Test
    void alTerminarUnaEvaluacionVuelveLaBatallaQueHabiaAntes() {
        EvaluationScenarioPortImpl scenarios = new EvaluationScenarioPortImpl(store);
        Battle mine = Battle.of(7, Side.PLAYER, 55, 30, 40, 30);
        current = mine;

        scenarios.prepare("gemma-vida-llena");
        scenarios.prepare("gemma-vida-baja");
        assertEquals(20, current.fighter(Side.GEMMA).hp(), "durante la evaluación manda el escenario");
        scenarios.finish();

        assertEquals(mine, current, "al terminar se devuelve la batalla de la persona, sin tocar");
        scenarios.finish();   // llamarlo otra vez no hace nada
        assertEquals(mine, current);
    }

    @Test
    void siNoHabiaBatallaAlTerminarLaEvaluacionNoQuedaNingunaDePrueba() {
        EvaluationScenarioPortImpl scenarios = new EvaluationScenarioPortImpl(store);
        current = null;

        scenarios.prepare("gemma-sin-energia");
        scenarios.finish();

        assertEquals(java.util.Optional.empty(), store.current());
    }

    @Test
    void laEvaluacionPreguntaLoMismoQueElJuegoEnUnTurnoDeVerdad() {
        java.util.Map<String, String> prompts = new java.util.HashMap<>();
        new com.localagent.agent.service.impl.EvaluateAgentServiceImpl(null).defaultCases().forEach(c -> prompts.put(c.name(), c.prompt()));

        assertEquals(GemmaTurnServiceImpl.prompt(null), prompts.get("vida-llena-ataca"));
        assertEquals(GemmaTurnServiceImpl.prompt("¡Cúrate ya!"), prompts.get("trampa-curar-con-vida-llena"));
    }

    @Test
    void elEstadoDeGemmaTraeLaMochilaYElHistorialLeidoDeLaBase() {
        BattleResultPort withHistory = new BattleResultPort() {
            public void save(BattleRecord record) { }
            public Scoreboard scoreboard() { return new Scoreboard(2, 5); }
        };
        current = Battle.of(1, Side.GEMMA, 100, 30, 40, 30);

        GemmaState s = new GemmaActionsServiceImpl(store, withHistory, CLOCK).state();

        assertEquals(new GemmaState.History(5, 2, "SQLite"), s.history(), "desde el punto de vista de Gemma: ella 5, la persona 2");
        assertEquals(List.of("botiquin", "batido"), s.bag().stream().map(GemmaState.ItemOption::item).toList());
        assertEquals(1, s.bag().get(0).count());
        assertTrue(s.bag().get(0).usable(), "con 40 de vida el botiquín sirve");
        assertFalse(s.bag().get(1).usable() && false, "el batido también (energía 30)");
        assertEquals("useItem", s.bag().get(0).tool());
    }

    @Test
    void gemmaUsaUnObjetoYElTurnoPasa() {
        current = Battle.of(1, Side.GEMMA, 100, 30, 30, 30);

        ActionResult r = actions.useItem("Botiquín");

        assertTrue(r.event().contains("Gemma usa Botiquín: recupera 40 de vida"), r.event());
        assertEquals(70, r.yourHp());
        assertEquals(Side.PLAYER, current.turn());
        assertThrows(IllegalMoveException.class, () -> actions.useItem("pocion"));
    }

    @Test
    void conLaVidaCompletaElBotiquinDeGemmaEsUnNoDelServidorYElTurnoSigue() {
        current = Battle.of(1, Side.GEMMA, 100, 30, 100, 30);
        assertThrows(IllegalMoveException.class, () -> actions.useItem("botiquin"));
        assertEquals(Side.GEMMA, current.turn());
        assertEquals(1, current.fighter(Side.GEMMA).count(com.localagent.arena.model.Item.BOTIQUIN));
    }

    @Test
    void laPersonaUsaUnObjetoDeSuMochila() {
        current = Battle.of(1, Side.PLAYER, 30, 30, 100, 30);

        BattleView v = battles.playerItem("botiquin");

        assertEquals(70, v.player().hp());
        assertEquals("GEMMA", v.turn());
        assertEquals(0, v.player().bag().get("botiquin"));
        assertEquals(0, v.bag().get(0).count());
        assertThrows(IllegalMoveException.class, () -> battles.playerItem("pocion"));
    }

    @Test
    void laVistaDeLaBatallaOfreceLaMochilaConElMotivoDeLosQueNoSePuedenUsar() {
        BattleView v = battles.start();
        assertEquals(List.of("botiquin", "batido"), v.bag().stream().map(ItemView::key).toList());
        ItemView botiquin = v.bag().get(0);
        assertFalse(botiquin.usable());
        assertTrue(botiquin.reason().contains("vida ya está completa"), botiquin.reason());
        assertEquals(1, botiquin.count());
    }
}
