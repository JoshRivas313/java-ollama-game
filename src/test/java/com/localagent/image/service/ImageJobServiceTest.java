package com.localagent.image.service;

import com.localagent.agent.model.AgentOptions;
import com.localagent.common.service.ModelBusyException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.localagent.image.dto.CreatedImage;
import com.localagent.image.model.ImageJob;

/** Los dibujos en segundo plano: el id llega enseguida y el resultado, el error o la cancelación se consultan después. */
class ImageJobServiceTest {

    private static final CreatedImage IMAGE = new CreatedImage("<svg/>", "m", 0, 5, null, List.of());
    private final ExecutorService executor = Executors.newCachedThreadPool();

    @AfterEach
    void stop() {
        executor.shutdownNow();
    }

    /** Un dibujante que espera la señal {@code release} antes de terminar, para observar el trabajo en curso. */
    private static final class Gated implements CreateImageUseCase {
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final RuntimeException failure;

        Gated(RuntimeException failure) {
            this.failure = failure;
        }

        public CreatedImage create(String description, AgentOptions options) {
            started.countDown();
            try {
                assertTrue(release.await(5, TimeUnit.SECONDS));
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            if (failure != null) throw failure;
            return IMAGE;
        }
    }

    private static ImageJob waitUntilFinished(ImageJobService jobs, String id) throws Exception {
        long deadline = System.currentTimeMillis() + 3000;
        while (System.currentTimeMillis() < deadline) {
            ImageJob j = jobs.find(id).orElseThrow();
            if (j.status() != ImageJob.Status.RUNNING) return j;
            Thread.sleep(10);
        }
        throw new AssertionError("el trabajo no terminó");
    }

    @Test
    void devuelveElIdSinEsperarAlModeloYElTrabajoQuedaEnCursoHastaQueTermina() throws Exception {
        Gated drawer = new Gated(null);
        ImageJobService jobs = new ImageJobService(drawer, executor, 5);

        String id = jobs.start("un sol", AgentOptions.defaults());

        assertTrue(drawer.started.await(2, TimeUnit.SECONDS));
        ImageJob running = jobs.find(id).orElseThrow();
        assertEquals(ImageJob.Status.RUNNING, running.status());
        assertNull(running.image());
        assertNull(running.error());

        drawer.release.countDown();
        ImageJob done = waitUntilFinished(jobs, id);
        assertEquals(ImageJob.Status.DONE, done.status());
        assertSame(IMAGE, done.image());
    }

    @Test
    void siElDibujoFallaElTrabajoGuardaLaCausaParaMostrarlaConSuMismoError() throws Exception {
        Gated drawer = new Gated(new ModelBusyException());
        ImageJobService jobs = new ImageJobService(drawer, executor, 5);

        String id = jobs.start("un sol", AgentOptions.defaults());
        drawer.release.countDown();

        ImageJob failed = waitUntilFinished(jobs, id);
        assertEquals(ImageJob.Status.FAILED, failed.status());
        assertTrue(failed.error() instanceof ModelBusyException);
        assertNull(failed.image());
    }

    @Test
    void cancelarDejaElTrabajoCanceladoYLoQueElModeloTermineDespuesSeDescarta() throws Exception {
        Gated drawer = new Gated(null);
        ImageJobService jobs = new ImageJobService(drawer, executor, 5);
        String id = jobs.start("un sol", AgentOptions.defaults());
        assertTrue(drawer.started.await(2, TimeUnit.SECONDS));

        assertTrue(jobs.cancel(id));
        assertEquals(ImageJob.Status.CANCELLED, jobs.find(id).orElseThrow().status());

        drawer.release.countDown();   // el modelo termina el dibujo, pero ya nadie lo espera
        Thread.sleep(150);
        ImageJob after = jobs.find(id).orElseThrow();
        assertEquals(ImageJob.Status.CANCELLED, after.status(), "no vuelve a DONE");
        assertNull(after.image());
    }

    @Test
    void noSePuedeCancelarLoQueYaTerminoNiLoQueNoExiste() throws Exception {
        Gated drawer = new Gated(null);
        ImageJobService jobs = new ImageJobService(drawer, executor, 5);
        String id = jobs.start("un sol", AgentOptions.defaults());
        drawer.release.countDown();
        waitUntilFinished(jobs, id);

        assertFalse(jobs.cancel(id));
        assertFalse(jobs.cancel("no-existe"));
        assertTrue(jobs.find("no-existe").isEmpty());
    }

    @Test
    void alLlegarAlTopeSeOlvidaElTerminadoMasAntiguoYNuncaUnoEnCurso() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        CountDownLatch holdThird = new CountDownLatch(1);
        CreateImageUseCase drawer = (d, o) -> {
            if (calls.incrementAndGet() == 3) {
                try { holdThird.await(5, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
            }
            return IMAGE;
        };
        ImageJobService jobs = new ImageJobService(drawer, executor, 2);

        String first = jobs.start("a", AgentOptions.defaults());
        waitUntilFinished(jobs, first);
        String second = jobs.start("b", AgentOptions.defaults());
        waitUntilFinished(jobs, second);
        String third = jobs.start("c", AgentOptions.defaults());   // tope de 2: se olvida el primero

        assertTrue(jobs.find(first).isEmpty(), "el más antiguo terminado se olvida");
        assertTrue(jobs.find(second).isPresent());
        assertTrue(jobs.find(third).isPresent());

        String fourth = jobs.start("d", AgentOptions.defaults());   // el tercero sigue en curso: no se toca; se olvida el segundo
        assertTrue(jobs.find(third).isPresent(), "uno en curso nunca se olvida");
        assertTrue(jobs.find(second).isEmpty());
        holdThird.countDown();
        waitUntilFinished(jobs, fourth);
    }

    @Test
    void unTopeInvalidoSeRechaza() {
        assertThrows(IllegalArgumentException.class, () -> new ImageJobService((d, o) -> IMAGE, executor, 0));
    }

    @Test
    void noAceptaMasTrabajosSiTodosLosHuecosEstanOcupados() {
        var jobs = new ImageJobService((d, o) -> IMAGE, task -> { }, 2);
        String first = jobs.start("a", AgentOptions.defaults());
        String second = jobs.start("b", AgentOptions.defaults());
        assertThrows(ModelBusyException.class, () -> jobs.start("c", AgentOptions.defaults()));
        assertTrue(jobs.find(first).isPresent());
        assertTrue(jobs.find(second).isPresent());
    }

    @Test
    void unaTareaRechazadaPorElEjecutorNoConsumeLaCapacidad() {
        AtomicInteger submitted = new AtomicInteger();
        var jobs = new ImageJobService((d, o) -> IMAGE, task -> {
            if (submitted.getAndIncrement() == 0) throw new java.util.concurrent.RejectedExecutionException();
        }, 1);
        assertThrows(java.util.concurrent.RejectedExecutionException.class, () -> jobs.start("a", AgentOptions.defaults()));
        assertTrue(jobs.find(jobs.start("b", AgentOptions.defaults())).isPresent());
    }
}
