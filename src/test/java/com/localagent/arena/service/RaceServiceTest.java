package com.localagent.arena.service;

import com.localagent.arena.service.impl.RaceServiceImpl;

import com.localagent.agent.model.AgentOptions;
import com.localagent.agent.model.ModelReply;
import com.localagent.common.model.ModelBusyException;
import com.localagent.common.service.ModelGate;
import com.localagent.common.model.ModelNotAllowedException;
import com.localagent.common.model.ModelPolicy;
import com.localagent.common.model.TokenUsage;
import com.localagent.image.model.InvalidImageException;
import com.localagent.image.service.ImageStreamPort;
import com.localagent.image.model.ImageStyle;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.localagent.arena.dto.RaceFinish;
import com.localagent.arena.dto.RaceReport;
import com.localagent.arena.dto.RaceUpdate;
import com.localagent.common.service.impl.ModelGateImpl;

/** La carrera con modelos de mentira que «escriben» un SVG trozo a trozo. */
class RaceServiceTest {

    private static final String SMALL = "<svg viewBox=\"0 0 10 10\"><circle cx=\"5\" cy=\"5\" r=\"2\" fill=\"red\"/></svg>";
    private static final String BIG = "<svg viewBox=\"0 0 10 10\"><g fill=\"blue\"><circle cx=\"5\" cy=\"5\" r=\"2\"/><rect x=\"1\" y=\"1\" width=\"3\" height=\"3\" fill=\"green\"/>"
            + "<line x1=\"0\" y1=\"0\" x2=\"9\" y2=\"9\" stroke=\"black\"/></g></svg>";

    private static List<String> chunksOf(String svg) {
        List<String> out = new ArrayList<>();
        int i = 0;
        while (i < svg.length()) {
            int next = Math.min(svg.length(), i + 20);
            out.add(svg.substring(i, next));
            i = next;
        }
        return out;
    }

    /** Cada modelo escribe lo que se le diga, tras la pausa que se le diga. */
    private static ImageStreamPort port(java.util.Map<String, String> svgs, java.util.Map<String, Long> pauseMs) {
        return (description, options, style, onText) -> {
            String model = options.model();
            String svg = svgs.get(model);
            if (svg == null) {
                throw new InvalidImageException("El modelo no devolvió un dibujo SVG.");
            }
            for (String chunk : chunksOf(svg)) {
                try {
                    Thread.sleep(pauseMs.getOrDefault(model, 0L));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                onText.accept(chunk);
            }
            return new ModelReply(svg, null, model, new TokenUsage(100, 50));
        };
    }

    private static RaceService race(ImageStreamPort port) {
        return new RaceServiceImpl(port, (c, d, o, t) -> { throw new IllegalStateException("no se usa"); }, new ModelPolicy(Set.of("rapido", "detallista", "roto")), new ModelGateImpl(1, Duration.ofMillis(50)));
    }

    private static final class Recorder implements RaceListener {
        final List<String> started = Collections.synchronizedList(new ArrayList<>());
        final List<RaceUpdate> updates = Collections.synchronizedList(new ArrayList<>());
        final List<RaceFinish> finishes = Collections.synchronizedList(new ArrayList<>());

        public void started(List<String> models) { started.addAll(models); }
        public void update(RaceUpdate u) { updates.add(u); }
        public void finish(RaceFinish f) { finishes.add(f); }
    }

    @Test
    void losDosModelosDibujanAlaVezYNoUnoTrasOtro() throws Exception {
        CountDownLatch bothInside = new CountDownLatch(2);
        CountDownLatch release = new CountDownLatch(1);
        ImageStreamPort port = (d, options, style, onText) -> {
            bothInside.countDown();
            try {
                // Si corrieran uno tras otro, el primero esperaría para siempre a que entrara el segundo.
                assertTrue(bothInside.await(5, TimeUnit.SECONDS), "los dos deberían estar dibujando a la vez");
                release.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            onText.accept(SMALL);
            return new ModelReply(SMALL, null, options.model());
        };
        Thread releaser = Thread.startVirtualThread(() -> {
            try {
                bothInside.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
                // nada
            }
            release.countDown();
        });

        RaceReport r = race(port).run("un gato", List.of("rapido", "detallista"), RaceListener.NONE);

        releaser.join();
        assertEquals(2, r.results().size());
        assertTrue(r.results().stream().allMatch(RaceFinish::ok));
    }

    @Test
    void cadaModeloEntregaSuDibujoAmedidaQueLoEscribeConSusCriterios() {
        Recorder rec = new Recorder();

        RaceReport r = race(port(java.util.Map.of("rapido", SMALL, "detallista", BIG), java.util.Map.of("detallista", 30L)))
                .run("un gato", List.of("rapido", "detallista"), rec);

        assertEquals(List.of("rapido", "detallista"), rec.started);
        assertFalse(rec.updates.isEmpty(), "hubo dibujos parciales mientras escribían");
        RaceUpdate lastBig = rec.updates.stream().filter(u -> u.model().equals("detallista")).reduce((a, b) -> b).orElseThrow();
        assertTrue(lastBig.shapes() >= 1 && lastBig.colors() >= 1, lastBig.toString());
        assertTrue(rec.updates.stream().noneMatch(u -> u.svg().contains("<script")), "todo lo que sale pasó por el sanitizador");
        // Los parciales de un mismo modelo solo crecen.
        int previous = 0;
        for (RaceUpdate u : rec.updates) {
            if (u.model().equals("detallista")) {
                assertTrue(u.shapes() >= previous, "las formas no disminuyen");
                previous = u.shapes();
            }
        }
        assertEquals(2, rec.finishes.size());
        RaceFinish big = r.results().stream().filter(f -> f.model().equals("detallista")).findFirst().orElseThrow();
        assertEquals(3, big.shapes());
        assertEquals(3, big.colors(), "azul del grupo, verde y negro");
        assertEquals(150, big.tokens());
    }

    @Test
    void elInformeDaUnGanadorPorCriterioYLoExplica() {
        RaceReport r = race(port(java.util.Map.of("rapido", SMALL, "detallista", BIG), java.util.Map.of("detallista", 40L)))
                .run("un gato", List.of("rapido", "detallista"), RaceListener.NONE);

        assertEquals("rapido", r.speedWinner());
        assertEquals("detallista", r.detailWinner(), "3 formas frente a 1");
        assertNull(r.cleanWinner(), "ninguno tuvo piezas descartadas: empate");
        assertTrue(r.interpretation().startsWith("rapido terminó primero"), r.interpretation());
        assertTrue(r.interpretation().contains("detallista dibujó más formas (3 frente a 1)"), r.interpretation());
        assertTrue(r.interpretation().contains("vota cuál se parece más"), r.interpretation());
    }

    @Test
    void siUnModeloNoPuedeDibujarElOtroSigueYElInformeLoDice() {
        RaceReport r = race(port(java.util.Map.of("rapido", SMALL), java.util.Map.of()))
                .run("un gato", List.of("rapido", "roto"), RaceListener.NONE);

        RaceFinish roto = r.results().stream().filter(f -> f.model().equals("roto")).findFirst().orElseThrow();
        assertFalse(roto.ok());
        assertTrue(roto.error().contains("no devolvió un dibujo"));
        assertEquals("rapido", r.speedWinner());
        assertTrue(r.interpretation().contains("rapido fue el único que entregó un dibujo"), r.interpretation());
    }

    @Test
    void unOyenteQueFallaNoRompeLaCarrera() {
        RaceListener broken = new RaceListener() {
            public void started(List<String> models) { throw new IllegalStateException("navegador cerrado"); }
            public void update(RaceUpdate update) { throw new IllegalStateException("navegador cerrado"); }
            public void finish(RaceFinish finish) { throw new IllegalStateException("navegador cerrado"); }
        };
        RaceReport r = race(port(java.util.Map.of("rapido", SMALL, "detallista", BIG), java.util.Map.of()))
                .run("un gato", List.of("rapido", "detallista"), broken);
        assertTrue(r.results().stream().allMatch(RaceFinish::ok));
    }

    @Test
    void validaLaDescripcionYLosModelosAntesDeTocarAlModelo() {
        ImageStreamPort never = (d, o, s, t) -> { throw new AssertionError("no debería llamarse al modelo"); };
        RaceService uc = race(never);
        assertThrows(InvalidImageException.class, () -> uc.run("  ", List.of("rapido", "detallista"), RaceListener.NONE));
        assertThrows(InvalidImageException.class, () -> uc.run("x".repeat(121), List.of("rapido", "detallista"), RaceListener.NONE));
        assertThrows(InvalidImageException.class, () -> uc.run("gato", List.of("rapido"), RaceListener.NONE));
        assertThrows(InvalidImageException.class, () -> uc.run("gato", List.of("rapido", "rapido"), RaceListener.NONE));
        assertThrows(ModelNotAllowedException.class, () -> uc.run("gato", List.of("rapido", "enorme"), RaceListener.NONE));
    }

    @Test
    void laCarreraUsaElTurnoUnicoDelModeloYRechazaSiEstaOcupado() throws Exception {
        ModelGate gate = new ModelGateImpl(1, Duration.ofMillis(50));
        CountDownLatch inside = new CountDownLatch(1);
        CountDownLatch free = new CountDownLatch(1);
        Thread other = Thread.startVirtualThread(() -> gate.run(() -> {
            inside.countDown();
            try {
                free.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
                // nada
            }
            return null;
        }));
        inside.await(5, TimeUnit.SECONDS);
        RaceService uc = new RaceServiceImpl(port(java.util.Map.of("rapido", SMALL, "detallista", BIG), java.util.Map.of()), (c, d, o, t) -> { throw new IllegalStateException("no se usa"); },
                new ModelPolicy(Set.of("rapido", "detallista")), gate);

        assertThrows(ModelBusyException.class, () -> uc.run("gato", List.of("rapido", "detallista"), RaceListener.NONE));

        free.countDown();
        other.join();
    }

    @Test
    void elEstiloQueSePideEsElDePersonaje() {
        List<ImageStyle> styles = Collections.synchronizedList(new ArrayList<>());
        ImageStreamPort port = (d, options, style, onText) -> {
            styles.add(style);
            onText.accept(SMALL);
            return new ModelReply(SMALL, null, options.model());
        };
        race(port).run("gato", List.of("rapido", "detallista"), RaceListener.NONE);
        assertEquals(List.of(ImageStyle.CHARACTER, ImageStyle.CHARACTER), styles);
    }

    @Test
    void siElFinalDelDibujoSeRompeSeEntregaLoUltimoQueSePudoDibujarMarcadoComoIncompleto() {
        String broken = "<svg viewBox=\"0 0 10 10\"><circle cx=\"5\" cy=\"5\" r=\"2\" fill=\"red\"/><rect x=\"1\" y=\"1\" width=\"3\" height=\"3\"/><g><rect x=\"1\" y=\"1\" wid";
        ImageStreamPort port = (d, options, style, onText) -> {
            String svg = options.model().equals("roto") ? broken : SMALL;
            for (String chunk : chunksOf(svg)) {
                onText.accept(chunk);
            }
            return new ModelReply(svg, null, options.model(), new TokenUsage(10, 10));
        };

        RaceReport r = race(port).run("un gato", List.of("rapido", "roto"), RaceListener.NONE);

        RaceFinish roto = r.results().stream().filter(f -> f.model().equals("roto")).findFirst().orElseThrow();
        assertTrue(roto.ok(), "hay algo que mostrar");
        assertTrue(roto.partial());
        assertTrue(roto.svg().contains("<circle") && !roto.svg().contains("wid"), roto.svg());
        assertEquals("rapido", r.speedWinner(), "quien se quedó a medias no gana en velocidad");
        assertTrue(r.interpretation().contains("roto se quedó a medias"), r.interpretation());
        assertTrue(r.interpretation().contains("rapido terminó su dibujo"), r.interpretation());
    }

    @Test
    void siElModeloFallaAMitadPeroYaHabiaDibujadoAlgoSeConservaLoDibujado() {
        ImageStreamPort port = (d, options, style, onText) -> {
            if (options.model().equals("roto")) {
                onText.accept("<svg viewBox=\"0 0 10 10\"><circle cx=\"5\" cy=\"5\" r=\"2\"/>");
                try {
                    Thread.sleep(400);   // más que el intervalo entre dibujos parciales
                } catch (InterruptedException ignored) {
                    // nada
                }
                onText.accept("<rect x=\"1\" y=\"1\" width=\"3\" height=\"3\"/>");
                throw new IllegalStateException("Ollama se cayó");
            }
            onText.accept(SMALL);
            return new ModelReply(SMALL, null, options.model());
        };

        RaceReport r = race(port).run("un gato", List.of("rapido", "roto"), RaceListener.NONE);

        RaceFinish roto = r.results().stream().filter(f -> f.model().equals("roto")).findFirst().orElseThrow();
        assertTrue(roto.ok() && roto.partial());
        assertTrue(roto.shapes() >= 1);
    }
}
