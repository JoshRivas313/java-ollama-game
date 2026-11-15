package com.localagent.arena.tools;

import com.localagent.agent.service.AgentTrace;
import com.localagent.agent.service.AgentTracePort;
import com.localagent.agent.tools.ToolRunner;
import com.localagent.arena.model.IllegalMoveException;
import com.localagent.arena.service.ActionResult;
import com.localagent.arena.service.GemmaActionsUseCase;
import com.localagent.arena.service.GemmaState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** El adaptador de las herramientas: pasa lo que manda el modelo, deja rastro y traduce los «no» del servidor a texto. */
class ArenaToolsTest {

    private final List<String> ok = new ArrayList<>();
    private final List<String> failed = new ArrayList<>();
    private final List<String> calls = new ArrayList<>();

    private final List<String> details = new ArrayList<>();

    private final AgentTracePort trace = new AgentTracePort() {
        public void begin() { }
        public void toolDetail(String tool, Map<String, Object> arguments, Object result, boolean failed) {
            details.add(tool + arguments + (failed ? " FALLÓ" : ""));
        }
        public void toolExecuted(String tool, Object result, boolean write) { ok.add(tool + (write ? " (escritura)" : "")); }
        public void toolFailed(String tool, String error, boolean write) { failed.add(tool + ": " + error); }
        public AgentTrace end() { return null; }
    };

    private final ActionResult result = new ActionResult("Gemma usa Golpe: 15 de daño a Tú", 100, 85, false);

    private final GemmaActionsUseCase actions = new GemmaActionsUseCase() {
        public GemmaState state() { calls.add("state"); return null; }
        public ActionResult attack(String move) { calls.add("attack:" + move); return result; }
        public ActionResult heal() { calls.add("heal"); throw new IllegalMoveException("La vida ya está completa (100/100): curar no sirve de nada"); }
        public ActionResult guard() { calls.add("guard"); return result; }
        public ActionResult useItem(String item) { calls.add("item:" + item); return result; }
    };

    private final ArenaTools tools = new ArenaTools(actions, new ToolRunner(trace));

    @Test
    void mirarLaBatallaSeRegistraComoLecturaYAtacarComoEscritura() {
        tools.getBattleState();
        Object r = tools.attack("rayo");

        assertSame(result, r);
        assertEquals(List.of("state", "attack:rayo"), calls);
        assertEquals(List.of("getBattleState", "attack (escritura)"), ok);
        assertTrue(failed.isEmpty());
    }

    @Test
    void unNoDelServidorLlegaAlModeloComoTextoYQuedaRegistradoComoFallo() {
        Object r = tools.heal();

        Map<?, ?> error = assertInstanceOf(Map.class, r);
        assertEquals("La vida ya está completa (100/100): curar no sirve de nada", error.get("error"));
        assertTrue(ok.isEmpty());
        assertEquals(1, failed.size());
        assertTrue(failed.get(0).startsWith("heal: "), failed.get(0));
    }

    @Test
    void protegerseTambienEsUnaEscritura() {
        tools.guard();
        assertEquals(List.of("guard (escritura)"), ok);
    }

    @Test
    void usarUnObjetoPasaElArgumentoYSeRegistraComoEscritura() {
        tools.useItem("botiquin");

        assertEquals(List.of("item:botiquin"), calls);
        assertEquals(List.of("useItem (escritura)"), ok);
    }

    @Test
    void elInspectorRecibeLosArgumentosQueMandoElModeloYElResultado() {
        tools.attack("rayo");
        tools.heal();   // el servidor dice que no

        assertEquals(List.of("attack{move=rayo}", "heal{} FALLÓ"), details);
    }
}
