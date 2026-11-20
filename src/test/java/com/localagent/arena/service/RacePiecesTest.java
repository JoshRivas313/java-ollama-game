package com.localagent.arena.service;

import com.localagent.arena.service.impl.RaceServiceImpl;

import com.localagent.agent.model.ModelReply;
import com.localagent.common.service.ModelGate;
import com.localagent.common.model.ModelPolicy;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.localagent.arena.dto.RaceFinish;
import com.localagent.arena.dto.RaceReport;
import com.localagent.arena.dto.RaceUpdate;
import com.localagent.arena.model.RaceMode;
import com.localagent.common.service.impl.ModelGateImpl;

/** La carrera en modo piezas: los modelos de mentira «escriben» líneas y Java dibuja lo que eligieron. */
class RacePiecesTest {

    private static final String FULL = "color: rojo\ndetalle: negro\ncuerpo: kimono\ncabeza: gato\nsombrero: casco_samurai\narma: espada_fuego\nextra: cola_gato\n";
    private static final String SHORT = "color: azul\ndetalle: blanco\ncuerpo: robot\ncabeza: robot\n";

    private static RaceService race(Map<String, String> replies) {
        CharacterDesignerPort designer = (catalog, description, options, onText) -> {
            String text = replies.get(options.model());
            if (text == null) {
                throw new IllegalStateException("Ollama se cayó");
            }
            int i = 0;
            while (i < text.length()) {
                int next = Math.min(text.length(), i + 7);
                onText.accept(text.substring(i, next));
                i = next;
            }
            return new ModelReply(text, null, options.model());
        };
        return new RaceServiceImpl((d, o, s, t) -> { throw new IllegalStateException("no se usa"); }, designer,
                new ModelPolicy(Set.of("a", "b")), new ModelGateImpl(1, Duration.ofMillis(50)));
    }

    @Test
    void cadaLineaNuevaAmpliaElDibujoYElFinalTrae24PiezasContadas() {
        List<RaceUpdate> updates = Collections.synchronizedList(new ArrayList<>());
        RaceListener rec = new RaceListener() {
            public void started(List<String> models) { }
            public void update(RaceUpdate u) { updates.add(u); }
            public void finish(RaceFinish f) { }
        };

        RaceReport r = race(Map.of("a", FULL, "b", SHORT)).run("un gato samurai", List.of("a", "b"), RaceMode.PIECES, rec);

        RaceFinish a = r.results().stream().filter(f -> f.model().equals("a")).findFirst().orElseThrow();
        RaceFinish b = r.results().stream().filter(f -> f.model().equals("b")).findFirst().orElseThrow();
        assertTrue(a.ok() && !a.partial());
        assertEquals(5, a.shapes(), "piezas elegidas");
        assertEquals(2, a.colors());
        assertEquals(0, a.removed());
        assertEquals(2, b.shapes());
        assertEquals("a", r.detailWinner(), "más piezas elegidas");
        List<Integer> pieces = updates.stream().filter(u -> u.model().equals("a")).map(RaceUpdate::shapes).toList();
        assertTrue(pieces.size() >= 3 && pieces.get(0) < pieces.get(pieces.size() - 1), "el dibujo va creciendo: " + pieces);
        assertTrue(a.svg().contains("<svg") && !a.svg().contains("script"));
        assertTrue(r.interpretation().contains("piezas"), r.interpretation());
        assertFalse(r.interpretation().contains("formas"), r.interpretation());
    }

    @Test
    void lasPiezasInventadasSeDescartanYSeCuentanComoPiezasDescartadas() {
        String invented = "color: rojo\ndetalle: negro\ncuerpo: kimono\ncabeza: unicornio\narma: lanzacohetes\n";

        RaceReport r = race(Map.of("a", FULL, "b", invented)).run("x", List.of("a", "b"), RaceMode.PIECES, RaceListener.NONE);

        RaceFinish b = r.results().stream().filter(f -> f.model().equals("b")).findFirst().orElseThrow();
        assertTrue(b.ok());
        assertEquals(1, b.shapes(), "solo el kimono existe");
        assertEquals(2, b.removed());
        assertEquals("a", r.cleanWinner());
        assertTrue(r.interpretation().contains("no existen en el catálogo"), r.interpretation());
    }

    @Test
    void siNingunaPiezaExisteElModeloNoPudo() {
        RaceReport r = race(Map.of("a", FULL, "b", "Claro, aqui tienes un personaje muy bonito\n")).run("x", List.of("a", "b"), RaceMode.PIECES, RaceListener.NONE);

        RaceFinish b = r.results().stream().filter(f -> f.model().equals("b")).findFirst().orElseThrow();
        assertFalse(b.ok());
        assertTrue(b.error().contains("ninguna pieza válida"), b.error());
        assertEquals("a", r.speedWinner());
    }

    @Test
    void siElModeloFallaAMitadSeConservaLoQueYaHabiaEligido() {
        CharacterDesignerPort designer = (catalog, description, options, onText) -> {
            if (options.model().equals("a")) {
                onText.accept(FULL);
                return new ModelReply(FULL, null, "a");
            }
            onText.accept("color: azul\ncuerpo: robot\ncabeza: robot\n");
            throw new IllegalStateException("Ollama se cayó");
        };
        RaceService uc = new RaceServiceImpl((d, o, s, t) -> { throw new IllegalStateException("no se usa"); }, designer,
                new ModelPolicy(Set.of("a", "b")), new ModelGateImpl(1, Duration.ofMillis(50)));

        RaceReport r = uc.run("x", List.of("a", "b"), RaceMode.PIECES, RaceListener.NONE);

        RaceFinish b = r.results().stream().filter(f -> f.model().equals("b")).findFirst().orElseThrow();
        assertTrue(b.ok() && b.partial());
        assertEquals(2, b.shapes());
        assertEquals("a", r.speedWinner(), "quien se quedó a medias no gana en velocidad");
        assertTrue(r.interpretation().contains("se cortó antes de elegir todas las piezas"), r.interpretation());
    }
}
