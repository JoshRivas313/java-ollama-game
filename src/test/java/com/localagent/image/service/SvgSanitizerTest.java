package com.localagent.image.service;

import com.localagent.image.model.InvalidImageException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.localagent.image.model.SvgSanitizer;

/**
 * Lo que escribe el modelo no es de fiar: el sanitizador RECONSTRUYE el SVG con elementos y atributos de una lista blanca. Estas
 * pruebas lo atacan con ejemplos hostiles y comprueban que nada peligroso sobrevive, y que un dibujo normal sale intacto.
 */
class SvgSanitizerTest {

    private static final List<String> PROHIBIDO = List.of("<script", "onload", "onclick", "onerror", "javascript:", "href",
            "foreignobject", "<style", "<image", "<use", "<iframe", "data:", "<!doctype", "<?xml", "<animate", "<set ", "alert(");

    private static String limpio(String svg) {
        return SvgSanitizer.sanitize(svg).svg();
    }

    private static void nadaPeligroso(String salida) {
        String bajo = salida.toLowerCase(Locale.ROOT);
        for (String malo : PROHIBIDO) {
            assertFalse(bajo.contains(malo), "no debe sobrevivir '" + malo + "': " + salida);
        }
    }

    // ---------- un dibujo normal sale intacto ----------

    @Test
    void unDibujoNormalConservaSusFormasColoresYTexto() {
        SvgSanitizer.Result r = SvgSanitizer.sanitize("""
                <svg viewBox="0 0 400 300" xmlns="http://www.w3.org/2000/svg">
                  <rect x="40" y="60" width="140" height="140" fill="#dc1e1e"/>
                  <circle cx="290" cy="130" r="70" fill="rgb(30,60,220)" stroke="black" stroke-width="3"/>
                  <path d="M10 10 L 50 80 Q 90 20, 120 80 Z" fill="none" stroke="green"/>
                  <text x="20" y="280" font-size="20" font-family="Arial, sans-serif">Local Agent</text>
                </svg>""");

        for (String atributo : List.of("<rect ", "x=\"40\"", "y=\"60\"", "width=\"140\"", "height=\"140\"", "fill=\"#dc1e1e\"", "</rect>")) {
            assertTrue(r.svg().contains(atributo), atributo + " en " + r.svg());
        }
        assertTrue(r.svg().contains("<circle") && r.svg().contains("rgb(30,60,220)"));
        assertTrue(r.svg().contains("d=\"M10 10 L 50 80 Q 90 20, 120 80 Z\""));
        assertTrue(r.svg().contains(">Local Agent</text>"));
        assertEquals(0, r.removed());
    }

    @Test
    void ponElEspacioDeNombresYElViewBoxPorDefectoYQuitaElTamanoFijo() {
        String svg = limpio("<svg width=\"9999\" height=\"9999\"><rect x=\"1\" y=\"1\" width=\"5\" height=\"5\"/></svg>");

        assertTrue(svg.startsWith("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 400 300\">"), svg);
        assertFalse(svg.contains("9999"), "el tamaño lo decide quien muestra el dibujo");
    }

    @Test
    void conservaElViewBoxQueEligioElModeloYLosDegradadosLocales() {
        String svg = limpio("""
                <svg viewBox="0 0 100 100"><defs><linearGradient id="g1"><stop offset="0" stop-color="#fff"/><stop offset="1" stop-color="#000"/></linearGradient></defs>
                <rect x="0" y="0" width="100" height="100" fill="url(#g1)"/></svg>""");

        assertTrue(svg.contains("viewBox=\"0 0 100 100\""));
        assertTrue(svg.contains("fill=\"url(#g1)\""), "una referencia a un degradado del mismo dibujo es legítima: " + svg);
        assertTrue(svg.contains("<linearGradient id=\"g1\">") && svg.contains("<stop offset=\"0\""));
    }

    // Caso real: el modelo escribió los colores del degradado en style="stop-color:..." y se perdían todos.
    @Test
    void lasDeclaracionesDePresentacionSegurasDeUnStyleSePasanAAtributosYElRestoSeDescarta() {
        SvgSanitizer.Result r = SvgSanitizer.sanitize("""
                <svg><defs><linearGradient id="g"><stop offset="0" style="stop-color:#FFD700;stop-opacity:1"/><stop offset="1" style="stop-color:rgb(255,0,0)"/></linearGradient></defs>
                <rect x="1" y="1" width="9" height="9" fill="blue" style="fill:url(#g); position:fixed; background:url(http://evil.example/a); stroke:black"/></svg>""");

        assertTrue(r.svg().contains("stop-color=\"#FFD700\"") && r.svg().contains("stop-opacity=\"1\""), r.svg());
        assertTrue(r.svg().contains("stop-color=\"rgb(255,0,0)\""), r.svg());
        assertTrue(r.svg().contains("fill=\"url(#g)\""), "el style pesa más que el atributo fill=blue: " + r.svg());
        assertTrue(r.svg().contains("stroke=\"black\""));
        assertFalse(r.svg().contains("style") || r.svg().contains("position") || r.svg().contains("evil") || r.svg().contains("blue"), r.svg());
        assertEquals(2, r.removed(), "position y background no se aceptan");
    }

    @Test
    void unStyleNuncaSeCopiaEnteroAunqueTodoSuContenidoParezcaInocente() {
        String svg = limpio("<svg><rect x=\"1\" y=\"1\" width=\"9\" height=\"9\" style=\"fill:red;javascript:alert(1);stroke:expression(alert(2));color:url(#a)\"/></svg>");

        nadaPeligroso(svg);
        assertFalse(svg.contains("style="), svg);
        assertTrue(svg.contains("fill=\"red\""));
        assertFalse(svg.contains("expression"), svg);
    }

    @Test
    void ningunAtributoSaleRepetidoCuandoElStyleYElAtributoCoinciden() {
        String svg = limpio("<svg><rect x=\"1\" y=\"1\" width=\"9\" height=\"9\" fill=\"red\" style=\"fill:green\"/></svg>");

        assertEquals(1, svg.split("fill=", -1).length - 1, svg);
        assertTrue(svg.contains("fill=\"green\""));
    }

    @Test
    void extraeElSvgDeUnBloqueDeCodigoYDeTextoAlrededor() {
        String svg = limpio("Claro, aquí tienes tu dibujo:\n```xml\n<svg viewBox=\"0 0 400 300\"><circle cx=\"5\" cy=\"5\" r=\"2\"/></svg>\n```\nEspero que te guste.");

        assertTrue(svg.startsWith("<svg") && svg.endsWith("</svg>"), svg);
        assertFalse(svg.contains("Claro") || svg.contains("```"));
    }

    // ---------- ataques ----------

    @Test
    void quitaScriptsConTodoSuContenido() {
        SvgSanitizer.Result r = SvgSanitizer.sanitize("<svg><script>alert(document.cookie)</script><rect x=\"1\" y=\"1\" width=\"5\" height=\"5\"/></svg>");

        nadaPeligroso(r.svg());
        assertTrue(r.svg().contains("<rect"), "el resto del dibujo sobrevive");
        assertEquals(1, r.removed());
    }

    @Test
    void quitaLosManejadoresDeEventosPeroConservaLaForma() {
        String svg = limpio("<svg onload=\"alert(1)\"><rect x=\"1\" y=\"1\" width=\"5\" height=\"5\" onclick=\"alert(2)\" onmouseover=\"alert(3)\" fill=\"red\"/></svg>");

        nadaPeligroso(svg);
        assertTrue(svg.contains("fill=\"red\""));
    }

    @Test
    void quitaForeignObjectConElHtmlQueLlevaDentro() {
        String svg = limpio("<svg><foreignObject><body xmlns=\"http://www.w3.org/1999/xhtml\"><img src=\"x\" onerror=\"alert(1)\"/></body></foreignObject><circle cx=\"1\" cy=\"1\" r=\"1\"/></svg>");

        nadaPeligroso(svg);
        assertFalse(svg.contains("<body") || svg.contains("<img"));
        assertTrue(svg.contains("<circle"));
    }

    @Test
    void quitaImagenesYEnlacesExternosEnTodasSusFormas() {
        String svg = limpio("""
                <svg xmlns:xlink="http://www.w3.org/1999/xlink">
                  <image href="http://evil.example/track.png" width="5" height="5"/>
                  <image xlink:href="https://evil.example/x.png" width="5" height="5"/>
                  <use href="#a"/><use xlink:href="http://evil.example/a.svg#b"/>
                  <a href="javascript:alert(1)"><rect x="1" y="1" width="5" height="5"/></a>
                  <rect x="2" y="2" width="5" height="5" href="http://evil.example"/>
                </svg>""");

        assertTrue(svg.contains("x=\"2\" y=\"2\""), "la forma legítima queda, sin su href");
        nadaPeligroso(svg);
        assertFalse(svg.contains("evil"), svg);
    }

    @Test
    void quitaLasHojasDeEstiloQuePodrianCargarRecursosExternos() {
        String svg = limpio("<svg><style>@import url(http://evil.example/x.css); rect{fill:url(http://evil.example/a)}</style><rect x=\"1\" y=\"1\" width=\"5\" height=\"5\" style=\"fill:url(http://evil.example/a)\"/></svg>");

        nadaPeligroso(svg);
        assertFalse(svg.contains("evil") || svg.contains("style"), svg);
    }

    @Test
    void quitaLasAnimacionesQuePodriaCambiarUnEnlaceOUnaccionDespues() {
        String svg = limpio("<svg><rect x=\"1\" y=\"1\" width=\"5\" height=\"5\"><animate attributeName=\"href\" to=\"javascript:alert(1)\"/><set attributeName=\"onclick\" to=\"alert(1)\"/></rect></svg>");

        nadaPeligroso(svg);
        assertFalse(svg.contains("animate") || svg.contains("attributeName"));
    }

    @Test
    void rechazaCualquierUrlQueNoSeaUnaReferenciaLocalYLosEsquemasPeligrosos() {
        String svg = limpio("""
                <svg>
                  <rect x="1" y="1" width="5" height="5" fill="url(http://evil.example/a)"/>
                  <rect x="2" y="2" width="5" height="5" fill="url(//evil.example/a)"/>
                  <rect x="3" y="3" width="5" height="5" fill="url('javascript:alert(1)')"/>
                  <rect x="4" y="4" width="5" height="5" stroke="javascript:alert(1)"/>
                  <rect x="5" y="5" width="5" height="5" fill="data:text/html;base64,PHNjcmlwdD4="/>
                  <rect x="6" y="6" width="5" height="5" fill="expression(alert(1))"/>
                  <rect x="7" y="7" width="5" height="5" fill="url(#ok)"/>
                </svg>""");

        nadaPeligroso(svg);
        assertFalse(svg.contains("evil") || svg.contains("expression"), svg);
        assertTrue(svg.contains("fill=\"url(#ok)\""));
    }

    // Sin ':' ni '/' el filtro de caracteres no la frena: solo la regla de url() lo hace (una URL relativa también es una carga).
    @Test
    void unaUrlRelativaSinCaracteresSospechososTambienSeRechazaYSoloLaReferenciaLocalSobrevive() {
        String svg = limpio("""
                <svg>
                  <rect x="1" y="1" width="5" height="5" fill="url(track)"/>
                  <rect x="2" y="2" width="5" height="5" fill="url(evil.example)"/>
                  <rect x="3" y="3" width="5" height="5" fill="url( #local )"/>
                  <rect x="4" y="4" width="5" height="5" fill="url(#local)"/>
                </svg>""");

        assertFalse(svg.contains("url(track)") || svg.contains("evil"), svg);
        assertTrue(svg.contains("url(#local)"), "la referencia local sí se conserva");
        assertEquals(1, svg.split(java.util.regex.Pattern.quote("url(#local)"), -1).length - 1, "solo la referencia bien escrita queda: " + svg);
    }

    @Test
    void unValorConComillasOAngulosEscondidosEnEntidadesSeDescarta() {
        // &quot; y &lt; llegan al código ya convertidos: sin esta defensa romperían el atributo al volver a escribirlo
        String svg = limpio("<svg><rect x=\"1\" y=\"1\" width=\"5\" height=\"5\" fill=\"red&quot; onload=&quot;alert(1)\"/><circle cx=\"1\" cy=\"1\" r=\"1\" fill=\"&lt;script&gt;\"/></svg>");

        nadaPeligroso(svg);
        assertFalse(svg.contains("&quot;") && svg.contains("onload"), svg);
        assertFalse(svg.contains("red"), "el valor entero se descarta, no se recorta: " + svg);
    }

    @Test
    void elTextoConHtmlSeEscapaYNoSeInterpreta() {
        String svg = limpio("<svg><text x=\"1\" y=\"1\">&lt;img src=x onerror=alert(1)&gt; &amp; <![CDATA[<script>alert(2)</script>]]></text></svg>");

        assertFalse(svg.contains("<img") || svg.contains("<script"), "queda como texto escapado: " + svg);
        assertTrue(svg.contains("&lt;img") && svg.contains("&amp;"), svg);
    }

    @Test
    void sinDoctypeNoHayEntidadesExternasNiExpansionDeEntidades() {
        String xxe = "<?xml version=\"1.0\"?><!DOCTYPE svg [<!ENTITY x SYSTEM \"file:///C:/Windows/win.ini\">]><svg><text x=\"1\" y=\"1\">&x;</text></svg>";
        String bomba = "<!DOCTYPE svg [<!ENTITY a \"aaaaaaaaaa\"><!ENTITY b \"&a;&a;&a;&a;&a;&a;&a;&a;&a;&a;\"><!ENTITY c \"&b;&b;&b;&b;&b;&b;&b;&b;&b;&b;\">]><svg><text x=\"1\" y=\"1\">&c;</text></svg>";

        assertThrows(InvalidImageException.class, () -> SvgSanitizer.sanitize(xxe));
        assertThrows(InvalidImageException.class, () -> SvgSanitizer.sanitize(bomba));
    }

    @Test
    void unElementoDeOtroEspacioDeNombresConNombrePeligrosoSeQuita() {
        String svg = limpio("<svg xmlns:x=\"http://www.w3.org/1999/xhtml\"><x:script>alert(1)</x:script><x:iframe src=\"http://evil.example\"/><rect x=\"1\" y=\"1\" width=\"5\" height=\"5\"/></svg>");

        nadaPeligroso(svg);
        assertFalse(svg.contains("evil"));
    }

    // ---------- límites y errores ----------

    @Test
    void elAnidamientoExcesivoSeCorta() {
        StringBuilder s = new StringBuilder("<svg>");
        for (int i = 0; i < 40; i++) s.append("<g>");
        s.append("<rect x=\"1\" y=\"1\" width=\"5\" height=\"5\"/>");
        for (int i = 0; i < 40; i++) s.append("</g>");
        s.append("<circle cx=\"1\" cy=\"1\" r=\"1\"/></svg>");

        String svg = limpio(s.toString());

        assertTrue(svg.split("<g>", -1).length - 1 <= 13, "no pasa de la profundidad máxima");
        assertTrue(svg.contains("<circle"), "lo que está a un nivel permitido se conserva");
    }

    @Test
    void unNumeroExcesivoDeElementosSeLimita() {
        StringBuilder s = new StringBuilder("<svg>");
        for (int i = 0; i < 2000; i++) s.append("<circle cx=\"1\" cy=\"1\" r=\"1\"/>");
        s.append("</svg>");

        SvgSanitizer.Result r = SvgSanitizer.sanitize(s.toString());

        assertTrue(r.svg().split("<circle", -1).length - 1 <= 400);
        assertTrue(r.removed() > 0);
    }

    @Test
    void unAtributoGigantescoSeDescartaYLaSalidaNoCrece() {
        String enorme = "M0 0 " + "L1 2 ".repeat(9000);   // 45.000 caracteres en un solo atributo

        SvgSanitizer.Result r = SvgSanitizer.sanitize("<svg><path d=\"" + enorme + "\"/><circle cx=\"1\" cy=\"1\" r=\"1\"/></svg>");

        assertTrue(r.svg().length() < 300, "no entrega los 45 KB: " + r.svg().length());
        assertTrue(r.removed() >= 1);
    }

    @Test
    void unDibujoQueSumaMasDelMaximoSeRechazaConUnMensajeDeQueEsDemasiadoComplejo() {
        String largo = "M0 0 " + "L1 2 ".repeat(190);   // ~950 caracteres: pasa el límite por atributo
        StringBuilder s = new StringBuilder("<svg>");
        for (int i = 0; i < 80; i++) s.append("<path d=\"").append(largo).append("\"/>");
        s.append("</svg>");

        InvalidImageException e = assertThrows(InvalidImageException.class, () -> SvgSanitizer.sanitize(s.toString()));

        assertTrue(e.getMessage().contains("demasiado complejo"), e.getMessage());
    }

    @Test
    void sinNingunSvgOConXmlRotoOSinFormasSeRechazaConUnMensajeUtil() {
        assertThrows(InvalidImageException.class, () -> SvgSanitizer.sanitize(null));
        assertThrows(InvalidImageException.class, () -> SvgSanitizer.sanitize("   "));
        assertThrows(InvalidImageException.class, () -> SvgSanitizer.sanitize("Lo siento, no puedo dibujar eso."));
        assertThrows(InvalidImageException.class, () -> SvgSanitizer.sanitize("<svg><rect x=\"1\"></svg>"), "XML mal formado");
        InvalidImageException vacio = assertThrows(InvalidImageException.class, () -> SvgSanitizer.sanitize("<svg></svg>"));
        assertTrue(vacio.getMessage().contains("vacío"), vacio.getMessage());
        assertThrows(InvalidImageException.class, () -> SvgSanitizer.sanitize("<svg><script>alert(1)</script></svg>"), "solo había un script: queda vacío");
    }

    @Test
    void laSalidaNuncaContieneNadaPeligrosoAunqueSeMezclenTodosLosAtaques() {   // o se rechaza el dibujo entero
        List<String> ataques = List.of(
                "<svg onload=\"alert(1)\"><script>alert(1)</script><rect x=\"1\" y=\"1\" width=\"5\" height=\"5\" onclick=\"alert(1)\"/></svg>",
                "<svg><a xlink:href=\"javascript:alert(1)\" xmlns:xlink=\"http://www.w3.org/1999/xlink\"><circle cx=\"1\" cy=\"1\" r=\"1\"/></a></svg>",
                "<svg><foreignObject><iframe src=\"javascript:alert(1)\"/></foreignObject><circle cx=\"1\" cy=\"1\" r=\"1\"/></svg>",
                "<svg><image href=\"data:image/svg+xml;base64,PHN2Zz48c2NyaXB0PmFsZXJ0KDEpPC9zY3JpcHQ+PC9zdmc+\"/><circle cx=\"1\" cy=\"1\" r=\"1\"/></svg>",
                "<svg><circle cx=\"1\" cy=\"1\" r=\"1\" fill=\"url(javascript:alert(1))\" stroke=\"expression(alert(1))\"/></svg>",
                "<svg><title>&lt;script&gt;alert(1)&lt;/script&gt;</title><circle cx=\"1\" cy=\"1\" r=\"1\"/></svg>");

        for (String ataque : ataques) {
            try {
                nadaPeligroso(limpio(ataque).replace("&lt;script&gt;", "").replace("&lt;/script&gt;", "").replace("alert(1)", ""));
            } catch (InvalidImageException rechazado) {
                // Rechazar es un resultado seguro: lo único inaceptable es que algo peligroso salga en la respuesta.
            }
        }
    }
}
