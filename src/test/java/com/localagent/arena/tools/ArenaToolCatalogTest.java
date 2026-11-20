package com.localagent.arena.tools;

import com.localagent.agent.model.AgentTrace;
import com.localagent.agent.service.AgentTracePort;
import com.localagent.agent.tools.ToolRunner;
import com.localagent.arena.dto.ActionResult;
import com.localagent.arena.service.GemmaActionsService;
import com.localagent.arena.dto.GemmaState;
import com.localagent.arena.dto.ToolInfo;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.localagent.arena.tools.impl.ToolCatalogPortImpl;

class ArenaToolCatalogTest {

    private final AgentTracePort trace = new AgentTracePort() {
        public void begin() { }
        public void toolExecuted(String tool, Object result, boolean write) { }
        public void toolFailed(String tool, String error, boolean write) { }
        public AgentTrace end() { return null; }
    };
    private final GemmaActionsService actions = new GemmaActionsService() {
        public GemmaState state() { return null; }
        public ActionResult attack(String move) { return null; }
        public ActionResult heal() { return null; }
        public ActionResult guard() { return null; }
        public ActionResult useItem(String item) { return null; }
    };
    private final List<ToolInfo> tools = new ToolCatalogPortImpl(new ArenaTools(actions, new ToolRunner(trace))).tools();

    private ToolInfo tool(String name) {
        return tools.stream().filter(t -> t.name().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void elCatalogoTieneLasCincoHerramientasQueVeElModelo() {
        assertEquals(List.of("attack", "getBattleState", "guard", "heal", "useItem"), tools.stream().map(ToolInfo::name).sorted().toList());
    }

    @Test
    void cadaHerramientaTraeSuDescripcionYElEsquemaJsonDeSusArgumentos() {
        assertTrue(tool("attack").description().contains("golpe"), tool("attack").description());
        assertTrue(tool("attack").inputSchema().contains("\"move\""), tool("attack").inputSchema());
        assertTrue(tool("useItem").inputSchema().contains("\"item\""), tool("useItem").inputSchema());
        assertTrue(tool("useItem").description().contains("botiquin"));
        assertFalse(tool("getBattleState").inputSchema().contains("\"move\""), "mirar la batalla no lleva argumentos");
    }

    @Test
    void sabeCualesEscribenYCualesSoloLeen() {
        assertFalse(tool("getBattleState").write());
        for (String name : List.of("attack", "heal", "guard", "useItem")) {
            assertTrue(tool(name).write(), name);
        }
    }
}
