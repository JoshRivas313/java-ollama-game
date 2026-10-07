package com.localagent.adapter.out.observability;

import com.localagent.application.dto.AgentTrace;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgentTraceAdapterTest {

    private final AgentTraceAdapter trace = new AgentTraceAdapter();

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
}
