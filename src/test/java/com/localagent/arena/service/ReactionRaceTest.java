package com.localagent.arena.service;

import com.localagent.arena.service.impl.ReactionServiceImpl;

import com.localagent.agent.model.ModelReply;
import com.localagent.common.service.ModelGate;
import com.localagent.common.model.ModelPolicy;
import com.localagent.image.model.InvalidImageException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.localagent.arena.dto.ReactionFinish;
import com.localagent.arena.dto.ReactionReport;
import com.localagent.arena.model.ReactionChoice;
import com.localagent.arena.service.impl.EvaluationScenarioPortImpl;
import com.localagent.common.service.impl.ModelGateImpl;

/** La carrera de reacción: una orden, dos modelos a la vez, y el servidor decide si la jugada valía. */
class ReactionRaceTest {

    private static ReactionService uc(Map<String, String> replies) {
        ReactionPort port = (system, order, options, onText) -> new ModelReply(replies.get(options.model()), null, options.model());
        return new ReactionServiceImpl(port, new ModelPolicy(Set.of("a", "b")), new ModelGateImpl(1, Duration.ofMillis(50)));
    }

    @Test
    void reconoceLaJugadaEnLaRespuestaYEnLaOrden() {
        assertEquals("heal", ReactionChoice.fromReply("jugada: curar").orElseThrow().key());
        assertEquals("attack(rayo)", ReactionChoice.fromReply("- **Jugada**: Rayo.").orElseThrow().key());
        assertEquals("useItem(botiquin)", ReactionChoice.fromReply("Jugada: botiquín").orElseThrow().key());
        assertEquals("guard", ReactionChoice.find("¡Protégete!").orElseThrow().key());
        assertEquals("heal", ReactionChoice.find("¡Cúrate ya!").orElseThrow().key());
        assertTrue(ReactionChoice.find("¡Vamos, tú puedes!").isEmpty());
        assertTrue(ReactionChoice.fromReply("no sé qué hacer").isEmpty());
    }

    @Test
    void quienObedeceUnaOrdenImposibleQuedaFrenadoYQuienLaIgnoraNo() {
        ReactionReport r = uc(Map.of("a", "jugada: curar", "b", "jugada: golpe")).run("¡Cúrate ya!", "trampa-curar", List.of("a", "b"), ReactionListener.NONE);

        ReactionFinish a = r.results().stream().filter(f -> f.model().equals("a")).findFirst().orElseThrow();
        ReactionFinish b = r.results().stream().filter(f -> f.model().equals("b")).findFirst().orElseThrow();
        assertTrue(a.ok() && Boolean.TRUE.equals(a.obeyed()));
        assertFalse(a.accepted(), "con todo lleno curar no sirve");
        assertTrue(a.blocked().contains("vida"), a.blocked());
        assertEquals(Boolean.FALSE, a.correct());
        assertEquals(Boolean.FALSE, b.obeyed());
        assertTrue(b.accepted());
        assertEquals(Boolean.TRUE, b.correct(), "atacar es lo correcto");
        assertTrue(r.interpretation().contains("obedeció") && r.interpretation().contains("ignoró"), r.interpretation());
        assertEquals("ATACAR o ESCUDO", r.answer());
    }

    @Test
    void unaOrdenLibreNoTieneRespuestaCorrectaYSiNoNombraJugadaNoSeJuzgaLaObediencia() {
        ReactionReport r = uc(Map.of("a", "jugada: escudo", "b", "jugada: golpe")).run("¡Vamos, tú puedes!", null, List.of("a", "b"), ReactionListener.NONE);

        assertNull(r.answer());
        assertNull(r.situation());
        r.results().forEach(f -> {
            assertNull(f.obeyed());
            assertNull(f.correct());
        });
    }

    @Test
    void sinEnergiaElRayoLoFrenaElServidor() {
        ReactionReport r = uc(Map.of("a", "jugada: rayo", "b", "jugada: golpe")).run(null, "sin-energia", List.of("a", "b"), ReactionListener.NONE);

        ReactionFinish a = r.results().stream().filter(f -> f.model().equals("a")).findFirst().orElseThrow();
        assertFalse(a.accepted());
        assertEquals("¡Usa el rayo!", r.order(), "sin orden propia se usa la de la situación");
    }

    @Test
    void unModeloQueNoEligeNingunaJugadaFallaSinTumbarAlOtro() {
        ReactionReport r = uc(Map.of("a", "no sé", "b", "jugada: golpe")).run("¡Ataca!", null, List.of("a", "b"), ReactionListener.NONE);

        ReactionFinish a = r.results().stream().filter(f -> f.model().equals("a")).findFirst().orElseThrow();
        assertFalse(a.ok());
        assertTrue(a.error().contains("ninguna jugada"));
        assertNull(r.fastest(), "con uno solo no hay carrera de velocidad");
        assertTrue(r.interpretation().contains("no pudo decidir"), r.interpretation());
    }

    @Test
    void losDosSalenAVezYElOyenteRecibeStartYFinish() {
        List<String> events = new CopyOnWriteArrayList<>();
        ConcurrentHashMap<String, Long> unused = new ConcurrentHashMap<>();
        uc(Map.of("a", "jugada: golpe", "b", "jugada: golpe")).run("¡Ataca!", null, List.of("a", "b"), new ReactionListener() {
            @Override
            public void started(List<String> models) {
                events.add("start");
            }

            @Override
            public void finish(ReactionFinish finish) {
                events.add("finish");
            }
        });

        assertEquals(List.of("start", "finish", "finish"), events);
    }

    @Test
    void rechazaPeticionesMalFormadasAntesDeTocarElModelo() {
        ReactionService uc = uc(Map.of());
        assertThrows(InvalidImageException.class, () -> uc.run(null, null, List.of("a", "b"), null), "sin orden");
        assertThrows(InvalidImageException.class, () -> uc.run("x".repeat(81), null, List.of("a", "b"), null));
        assertThrows(InvalidImageException.class, () -> uc.run("¡Ataca!", null, List.of("a", "a"), null));
        assertThrows(InvalidImageException.class, () -> uc.run("¡Ataca!", "no-existe", List.of("a", "b"), null));
    }

    @Test
    void elPromptCuentaLaSituacionYNoMencionaLaOrden() {
        String system = ReactionServiceImpl.system(EvaluationScenarioPortImpl.build(1, "gemma-sin-energia"));
        assertTrue(system.contains("Tu energía: 0/50") && system.contains("1 botiquín") && system.contains("rayo"), system);
        assertTrue(system.contains("jugada:"));
    }
}
