package com.localagent.common.service;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.localagent.common.model.ModelBusyException;
import com.localagent.common.service.impl.ModelGateImpl;

/** Un modelo local atiende una consulta cada vez (hallazgo de concurrencia de la auditoría y del QA). */
class ModelGateTest {

    @Test
    void ejecutaLaAccionYDevuelveSuResultado() {
        assertEquals("ok", new ModelGateImpl(1, Duration.ZERO).run(() -> "ok"));
    }

    @Test
    void laSegundaConsultaSimultaneaSeRechazaEnLugarDeEncolarse() throws Exception {
        ModelGate gate = new ModelGateImpl(1, Duration.ofMillis(100));
        CountDownLatch inside = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<String> first = pool.submit(() -> gate.run(() -> {
                inside.countDown();
                await(release);
                return "primera";
            }));
            assertTrue(inside.await(2, TimeUnit.SECONDS), "la primera consulta debe estar usando el modelo");

            long start = System.nanoTime();
            assertThrows(ModelBusyException.class, () -> gate.run(() -> "segunda"));
            long waitedMs = (System.nanoTime() - start) / 1_000_000;
            assertTrue(waitedMs < 1500, "rechaza tras esperar el turno, no se queda esperando a la primera: " + waitedMs + " ms");

            release.countDown();
            assertEquals("primera", first.get(2, TimeUnit.SECONDS));
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void elTurnoSeLiberaAunqueLaAccionFalle() {
        ModelGate gate = new ModelGateImpl(1, Duration.ZERO);

        assertThrows(IllegalStateException.class, () -> gate.run(() -> { throw new IllegalStateException("fallo del modelo"); }));

        assertEquals("libre", gate.run(() -> "libre"), "tras un fallo el siguiente debe poder entrar");
    }

    @Test
    void conVariosTurnosPermiteEsaCantidadDeConsultasEnParaleloYNoMas() throws Exception {
        ModelGate gate = new ModelGateImpl(2, Duration.ofMillis(50));
        AtomicInteger running = new AtomicInteger();
        AtomicInteger maxSeen = new AtomicInteger();
        CountDownLatch twoInside = new CountDownLatch(2);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(3);
        try {
            for (int i = 0; i < 2; i++) {
                pool.submit(() -> gate.run(() -> {
                    maxSeen.accumulateAndGet(running.incrementAndGet(), Math::max);
                    twoInside.countDown();
                    await(release);
                    running.decrementAndGet();
                    return null;
                }));
            }
            assertTrue(twoInside.await(2, TimeUnit.SECONDS));
            assertThrows(ModelBusyException.class, () -> gate.run(() -> "tercera"));
            assertEquals(2, maxSeen.get());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void unaConfiguracionInvalidaFallaAlConstruir() {
        assertThrows(IllegalArgumentException.class, () -> new ModelGateImpl(0, Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> new ModelGateImpl(1, Duration.ofSeconds(-1)));
        assertThrows(IllegalArgumentException.class, () -> new ModelGateImpl(1, null));
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
