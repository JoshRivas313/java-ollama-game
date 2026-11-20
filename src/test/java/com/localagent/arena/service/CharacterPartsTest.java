package com.localagent.arena.service;

import com.localagent.image.model.SvgSanitizer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.localagent.arena.model.CharacterSheet;
import com.localagent.arena.model.PieceCatalog;
import com.localagent.arena.model.CharacterCatalog;
import com.localagent.arena.service.impl.CharacterRenderer;

/** El catálogo, la lectura de lo que elige el modelo y el dibujo que Java compone con eso. */
class CharacterPartsTest {

    private static final String SAMURAI_CAT = """
            color: rojo
            detalle: negro
            cuerpo: kimono
            cabeza: gato
            sombrero: casco_samurai
            arma: espada_fuego
            extra: cola_gato
            """;

    @Test
    void cadaPiezaDelCatalogoSeDibujaSinQueElSanitizadorDescarteNada() {
        for (String slot : CharacterCatalog.INSTANCE.askOrder()) {
            for (String piece : CharacterCatalog.INSTANCE.piecesOf(slot)) {
                if (piece.equals(PieceCatalog.NONE)) {
                    continue;
                }
                CharacterSheet sheet = new CharacterSheet(java.util.Map.of(slot, piece), "rojo", "negro", 0);
                SvgSanitizer.Result drawn = CharacterRenderer.render(CharacterCatalog.INSTANCE, sheet);
                assertEquals(0, drawn.removed(), slot + "/" + piece + " tiene algo que el sanitizador rechaza");
                assertTrue(drawn.shapes() > 0, slot + "/" + piece);
            }
        }
    }

    @Test
    void leeLasSieteLineasYSusPiezas() {
        CharacterSheet sheet = CharacterSheet.parse(CharacterCatalog.INSTANCE, SAMURAI_CAT, true);
        assertEquals("kimono", sheet.pieces().get("cuerpo"));
        assertEquals("gato", sheet.pieces().get("cabeza"));
        assertEquals("casco_samurai", sheet.pieces().get("sombrero"));
        assertEquals("espada_fuego", sheet.pieces().get("arma"));
        assertEquals("cola_gato", sheet.pieces().get("extra"));
        assertEquals("rojo", sheet.color());
        assertEquals("negro", sheet.detail());
        assertEquals(5, sheet.pieceCount());
        assertEquals(2, sheet.colorCount());
        assertEquals(0, sheet.invented());
    }

    @Test
    void esTolerantePeroNoSeInventaPiezas() {
        String messy = "- **Color**: Rojo.\n\"detalle\": \"Negro\",\nCuerpo = Túnica larga\ncabeza: unicornio\narma: Espada de Fuego\nextra: ninguno\n";
        CharacterSheet sheet = CharacterSheet.parse(CharacterCatalog.INSTANCE, messy, true);
        assertEquals("rojo", sheet.color());
        assertEquals("negro", sheet.detail());
        assertEquals("tunica_larga", sheet.pieces().get("cuerpo"));
        assertEquals("espada_fuego", sheet.pieces().get("arma"));
        assertNull(sheet.pieces().get("cabeza"), "unicornio no existe en el catálogo");
        assertEquals(1, sheet.invented());
        assertEquals(2, sheet.pieceCount(), "ninguno no cuenta como pieza");
    }

    @Test
    void sinLaLineaTerminadaNoSeLeeLaUltima() {
        String partial = "color: rojo\ncuerpo: kimono\ncabeza: ga";
        assertEquals(1, CharacterSheet.parse(CharacterCatalog.INSTANCE, partial, false).pieceCount());
        assertFalse(CharacterSheet.parse(CharacterCatalog.INSTANCE, partial, false).pieces().containsKey("cabeza"));
        assertEquals(1, CharacterSheet.parse(CharacterCatalog.INSTANCE, partial, false).invented() + 1, "una línea a medias no se cuenta como inventada");
        assertEquals(1, CharacterSheet.parse(CharacterCatalog.INSTANCE, partial, true).invented(), "ya terminó: «ga» no existe");
    }

    @Test
    void aunSinColoresSeDibujaConLosPorDefecto() {
        CharacterSheet sheet = CharacterSheet.parse(CharacterCatalog.INSTANCE, "cuerpo: robot\ncabeza: robot\n", true);
        assertTrue(sheet.drawable());
        String svg = CharacterRenderer.render(CharacterCatalog.INSTANCE, sheet).svg();
        assertTrue(svg.contains("#7d8590"), "color principal por defecto (gris)");
    }

    @Test
    void lasPiezasSePintanConLosColoresElegidosYEnElOrdenCorrecto() {
        String svg = CharacterRenderer.render(CharacterCatalog.INSTANCE, CharacterSheet.parse(CharacterCatalog.INSTANCE, SAMURAI_CAT, true)).svg();
        assertTrue(svg.contains("#c0392b"), "rojo");
        assertTrue(svg.contains("#22202a"), "negro");
        assertTrue(svg.indexOf("stroke-width=\"9\"") < svg.indexOf("points=\"38,68 82,68"), "la cola va detrás del cuerpo");
        assertTrue(svg.lastIndexOf("#ff7a1a") > svg.lastIndexOf("#ffc300") - 400, "la espada va delante");
    }

    @Test
    void elPromptListaTodasLasPiezasYSoloEsas() {
        String prompt = CharacterCatalog.INSTANCE.prompt();
        for (String slot : CharacterCatalog.INSTANCE.askOrder()) {
            for (String piece : CharacterCatalog.INSTANCE.piecesOf(slot)) {
                assertTrue(prompt.contains(piece), piece);
            }
        }
        for (String color : CharacterCatalog.INSTANCE.colors()) {
            assertTrue(prompt.contains(color), color);
        }
    }
}
