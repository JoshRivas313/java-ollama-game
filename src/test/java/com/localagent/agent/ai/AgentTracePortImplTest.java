package com.localagent.agent.ai;

import com.localagent.agent.model.AgentTrace;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.localagent.agent.ai.impl.AgentTracePortImpl;

class AgentTracePortImplTest {

    private final AgentTracePortImpl trace = new AgentTracePortImpl();

    @Test
    void registraHerramientasResultadosYErrores() {
        trace.begin();
        trace.toolExecuted("getLowStockProducts", "datos", false);
        trace.toolFailed("createRestockOrder", "no cuadra", true);
        AgentTrace t = trace.end();

        assertEquals(java.util.List.of("getLowStockProducts", "createRestockOrder"), t.toolsUsed());
        assertEquals("datos", t.toolResults().get("getLowStockProducts"));
        assertEquals(java.util.List.of("createRestockOrder: no cuadra"), t.toolErrors());
        assertTrue(t.attemptedWrite(), "un intento de escritura fallido también cuenta");
    }

    @Test
    void registraCuandoTerminoCadaHerramientaEnOrdenYConTiemposNoDecrecientes() throws Exception {
        trace.begin();
        Thread.sleep(30);
        trace.toolExecuted("getLowStockProducts", "x", false);
        Thread.sleep(30);
        trace.toolFailed("createRestockOrder", "no cuadra", true);
        java.util.List<AgentTrace.ToolCall> calls = trace.end().calls();

        assertEquals(java.util.List.of("getLowStockProducts", "createRestockOrder"), calls.stream().map(AgentTrace.ToolCall::tool).toList());
        assertEquals(java.util.List.of(false, true), calls.stream().map(AgentTrace.ToolCall::failed).toList());
        assertTrue(calls.get(0).atMs() >= 25, "esperó ~30 ms antes de la primera: " + calls.get(0).atMs());
        assertTrue(calls.get(1).atMs() >= calls.get(0).atMs() + 25, "la segunda llega después: " + calls);
    }

    @Test
    void cadaConsultaMideDesdeSuPropioInicio() throws Exception {
        trace.begin();
        trace.toolExecuted("a", "x", false);
        Thread.sleep(60);
        trace.end();

        trace.begin();
        trace.toolExecuted("b", "x", false);
        assertTrue(trace.end().calls().get(0).atMs() < 50, "la segunda consulta no hereda el reloj de la primera");
    }

    @Test
    void sinEscrituraElIndicadorQuedaApagado() {
        trace.begin();
        trace.toolExecuted("getProductByName", "x", false);
        assertFalse(trace.end().attemptedWrite());
    }

    @Test
    void terminarSinEmpezarDevuelveUnaTrazaVaciaYNoFallaNiFiltraEstadoPrevio() {
        trace.begin();
        trace.toolExecuted("a", "x", true);
        trace.end();
        AgentTrace vacia = trace.end();
        assertTrue(vacia.toolsUsed().isEmpty());
        assertFalse(vacia.attemptedWrite());
    }

    // Dos consultas a la vez (cada una en su hilo) no deben mezclar sus herramientas.
    @Test
    void lasConsultasConcurrentesNoMezclanSusTrazas() throws Exception {
        CountDownLatch bothStarted = new CountDownLatch(2);
        AtomicReference<AgentTrace> a = new AtomicReference<>();
        AtomicReference<AgentTrace> b = new AtomicReference<>();

        Thread ta = new Thread(() -> run("toolA", false, bothStarted, a));
        Thread tb = new Thread(() -> run("toolB", true, bothStarted, b));
        ta.start(); tb.start(); ta.join(); tb.join();

        assertEquals(java.util.List.of("toolA"), a.get().toolsUsed());
        assertFalse(a.get().attemptedWrite());
        assertEquals(java.util.List.of("toolB"), b.get().toolsUsed());
        assertTrue(b.get().attemptedWrite());
    }

    private void run(String tool, boolean write, CountDownLatch latch, AtomicReference<AgentTrace> out) {
        trace.begin();
        latch.countDown();
        try { latch.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        trace.toolExecuted(tool, "r", write);
        out.set(trace.end());
    }

    @Test
    void avisaAlOyenteCadaVezQueTerminaUnaHerramientaEnOrdenYConSuTiempo() {
        java.util.List<com.localagent.agent.model.Progress> seen = new java.util.ArrayList<>();
        trace.begin(seen::add);
        trace.toolExecuted("getLowStockProducts", "x", false);
        trace.toolFailed("createRestockOrder", "no cuadra", true);
        trace.end();

        assertEquals(java.util.List.of("getLowStockProducts", "createRestockOrder"), seen.stream().map(com.localagent.agent.model.Progress::detail).toList());
        assertEquals(java.util.List.of(false, true), seen.stream().map(com.localagent.agent.model.Progress::failed).toList());
        assertTrue(seen.stream().allMatch(p -> p.phase().equals("TOOL")));
        assertTrue(seen.get(0).atMs() <= seen.get(1).atMs());
    }

    @Test
    void sinOyenteElRegistroFuncionaIgual() {
        trace.begin();
        trace.toolExecuted("getLowStockProducts", "x", false);

        assertEquals(java.util.List.of("getLowStockProducts"), trace.end().toolsUsed());
    }
}
