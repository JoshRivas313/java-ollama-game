package com.localagent.image.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.localagent.image.model.PartialSvg;
import com.localagent.image.model.SvgSanitizer;

/** Lo que el modelo lleva escrito a medias se convierte en un SVG completo que se puede reconstruir. */
class PartialSvgTest {

    @Test
    void sinNingunaEtiquetaTerminadaNoHayNadaQueDibujar() {
        assertTrue(PartialSvg.snapshot(null).isEmpty());
        assertTrue(PartialSvg.snapshot("").isEmpty());
        assertTrue(PartialSvg.snapshot("Claro, aquí tienes el dibujo").isEmpty());
        assertTrue(PartialSvg.snapshot("<svg viewBox=\"0 0 10 10\"").isEmpty(), "la etiqueta de apertura aún no terminó");
    }

    @Test
    void cortaEnLaUltimaEtiquetaTerminadaYCierraLoQueQuedoAbierto() {
        String partial = "<svg viewBox=\"0 0 10 10\"><g fill=\"red\"><circle cx=\"5\" cy=\"5\" r=\"2\"/><rect x=\"1\" y=\"1\" wid";
        assertEquals("<svg viewBox=\"0 0 10 10\"><g fill=\"red\"><circle cx=\"5\" cy=\"5\" r=\"2\"/></g></svg>",
                PartialSvg.snapshot(partial).orElseThrow());
    }

    @Test
    void ignoraLoQueHayAntesDelSvgYLasValladasDeCodigo() {
        String partial = "```xml\n<svg viewBox=\"0 0 10 10\"><rect x=\"1\" y=\"1\" width=\"3\" height=\"3\"/>";
        assertEquals("<svg viewBox=\"0 0 10 10\"><rect x=\"1\" y=\"1\" width=\"3\" height=\"3\"/></svg>", PartialSvg.snapshot(partial).orElseThrow());
    }

    @Test
    void siElSvgYaTerminoNoSeAnadeNiSeConservaLoQueSigue() {
        String done = "<svg><rect x=\"1\" y=\"1\" width=\"3\" height=\"3\"/></svg>\nEspero que te guste";
        assertEquals("<svg><rect x=\"1\" y=\"1\" width=\"3\" height=\"3\"/></svg>", PartialSvg.snapshot(done).orElseThrow());
    }

    @Test
    void unaEtiquetaDeCierreCierraTambienLasQueQuedaronAbiertasDentro() {
        String partial = "<svg><g><g><rect x=\"1\" y=\"1\" width=\"3\" height=\"3\"/></g>";
        assertEquals("<svg><g><g><rect x=\"1\" y=\"1\" width=\"3\" height=\"3\"/></g></g></svg>", PartialSvg.snapshot(partial).orElseThrow());
    }

    @Test
    void elResultadoSeReconstruyeConElSanitizadorYSeCuentanLasFormas() {
        String partial = "<svg viewBox=\"0 0 10 10\"><circle cx=\"5\" cy=\"5\" r=\"2\" fill=\"red\"/><script>alert(1)</script><rect x=\"1\" y=\"1\" wid";
        SvgSanitizer.Result safe = SvgSanitizer.sanitize(PartialSvg.snapshot(partial).orElseThrow());
        assertEquals(1, safe.shapes());
        assertEquals(1, safe.removed(), "el script se descarta y se cuenta");
        assertTrue(!safe.svg().contains("script"));
    }

    @Test
    void lasFormasDentroDeDefsSeDefinenPeroNoSeCuentanComoDibujadas() {
        SvgSanitizer.Result safe = SvgSanitizer.sanitize(
                "<svg><defs><rect id=\"a\" width=\"5\" height=\"5\"/><circle id=\"b\" r=\"2\"/></defs><circle cx=\"5\" cy=\"5\" r=\"2\"/></svg>");
        assertEquals(1, safe.shapes());
    }
}
