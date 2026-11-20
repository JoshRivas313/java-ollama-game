package com.localagent.arena.service;

import com.localagent.arena.service.impl.RaceServiceImpl;

import com.localagent.agent.model.ModelReply;
import com.localagent.common.service.ModelGate;
import com.localagent.common.model.ModelPolicy;
import com.localagent.image.model.SvgSanitizer;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.localagent.arena.dto.RaceFinish;
import com.localagent.arena.dto.RaceReport;
import com.localagent.arena.model.CharacterSheet;
import com.localagent.arena.model.PieceCatalog;
import com.localagent.arena.model.RaceMode;
import com.localagent.arena.model.CharacterCatalog;
import com.localagent.arena.model.SceneCatalog;
import com.localagent.arena.service.impl.CharacterRenderer;
import com.localagent.common.service.impl.ModelGateImpl;

/** El catálogo de lugares: cada pieza se dibuja limpia y la carrera en modo lugar funciona igual que la de personajes. */
class ScenePartsTest {

    private static final PieceCatalog SCENES = SceneCatalog.INSTANCE;
    private static final String AYACUCHO = "color: blanco\ndetalle: rojo\ncielo: despejado\nmontanas: andes\nsuelo: adoquin\nedificios: iglesia_colonial\ncerca: llamas\nclima: ninguno\n";

    @Test
    void cadaPiezaDeLugarSeDibujaSinQueElSanitizadorDescarteNada() {
        for (String slot : SCENES.askOrder()) {
            for (String piece : SCENES.piecesOf(slot)) {
                if (piece.equals(PieceCatalog.NONE)) {
                    continue;
                }
                CharacterSheet sheet = new CharacterSheet(Map.of(slot, piece), "blanco", "rojo", 0);
                SvgSanitizer.Result drawn = CharacterRenderer.render(SCENES, sheet);
                assertEquals(0, drawn.removed(), slot + "/" + piece + " tiene algo que el sanitizador rechaza");
                assertTrue(drawn.shapes() > 0, slot + "/" + piece);
            }
        }
    }

    @Test
    void unLugarCompletoUsaElLienzoApaisadoYSePintaConLosColoresElegidos() {
        CharacterSheet sheet = CharacterSheet.parse(SCENES, AYACUCHO, true);
        assertEquals(5, sheet.pieceCount(), "cielo, montañas, suelo, edificios y cerca; clima es ninguno y no cuenta");
        assertEquals(2, sheet.colorCount());
        String svg = CharacterRenderer.render(SCENES, sheet).svg();
        assertTrue(svg.contains("viewBox=\"0 0 160 120\"") && svg.contains("#f4f1ea") && svg.contains("#c0392b"), svg);
    }

    @Test
    void lasPiezasDePersonajeNoValenEnUnLugarYAlReves() {
        CharacterSheet mixed = CharacterSheet.parse(SCENES, "cuerpo: kimono\ncabeza: gato\ncielo: noche\nedificios: gato\n", true);
        assertEquals(1, mixed.pieceCount(), "solo el cielo existe en el catálogo de lugares");
        assertEquals(1, mixed.invented(), "edificios: gato no existe");
        CharacterSheet reverse = CharacterSheet.parse(CharacterCatalog.INSTANCE, AYACUCHO, true);
        assertEquals(0, reverse.pieceCount(), "ninguna ranura de lugar existe en el catálogo de personajes");
        assertTrue(!reverse.drawable());
    }

    @Test
    void elPromptDeLugaresListaSusPiezasYNoLasDePersonajes() {
        String prompt = SCENES.prompt();
        for (String slot : SCENES.askOrder()) {
            for (String piece : SCENES.piecesOf(slot)) {
                assertTrue(prompt.contains(piece), piece);
            }
        }
        assertTrue(prompt.contains("iglesia_colonial") && prompt.contains("andes") && prompt.contains("escenarios"));
        assertTrue(!prompt.contains("kimono") && !prompt.contains("espada_fuego"));
        assertTrue(prompt.contains("8 líneas"), "color, detalle y seis ranuras");
    }

    @Test
    void laCarreraEnModoLugarDibujaLaCiudadYAvisaCuandoPidenAlgoQueNoExiste() {
        CharacterDesignerPort designer = (catalog, description, options, onText) -> {
            assertEquals(SCENES, catalog, "el modo lugar usa el catálogo de lugares");
            String reply = options.model().equals("a") ? AYACUCHO : "cielo: despejado\nedificios: nave_espacial\n";
            onText.accept(reply);
            return new ModelReply(reply, null, options.model());
        };
        RaceService uc = new RaceServiceImpl((d, o, s, t) -> { throw new IllegalStateException("no se usa"); }, designer,
                new ModelPolicy(Set.of("a", "b")), new ModelGateImpl(1, Duration.ofMillis(50)));

        RaceReport r = uc.run("La ciudad de Ayacucho", List.of("a", "b"), RaceMode.SCENE, RaceListener.NONE);

        RaceFinish a = r.results().stream().filter(f -> f.model().equals("a")).findFirst().orElseThrow();
        RaceFinish b = r.results().stream().filter(f -> f.model().equals("b")).findFirst().orElseThrow();
        assertTrue(a.ok() && a.svg().contains("viewBox=\"0 0 160 120\""), a.svg());
        assertEquals(5, a.shapes());
        assertTrue(b.ok());
        assertEquals(1, b.shapes(), "solo el cielo existe");
        assertEquals(1, b.removed(), "nave_espacial no está en el catálogo");
        assertEquals("a", r.cleanWinner());
    }
}
