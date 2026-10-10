package com.localagent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.localagent.application.usecase.SvgSanitizer;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * La galería (static/gallery.json) se muestra tal cual en la página: sus dibujos deben ser ya los que habría devuelto el servidor,
 * es decir, pasar por el sanitizador sin cambiar. Así nadie puede colar un SVG a mano con un script o un recurso externo.
 */
class GalleryFileTest {

    private JsonNode gallery() throws Exception {
        try (InputStream in = new ClassPathResource("static/gallery.json").getInputStream()) {
            return new ObjectMapper().readTree(in);
        }
    }

    @Test
    void cadaDibujoDeLaGaleriaYaEsUnSvgReconstruidoPorElSanitizadorYNoSeLeQuitaNada() throws Exception {
        JsonNode gallery = gallery();
        assertTrue(gallery.size() >= 3, "los tres ejemplos de la página");

        for (JsonNode entry : gallery) {
            String svg = entry.get("svg").asText();
            SvgSanitizer.Result safe = SvgSanitizer.sanitize(svg);
            assertEquals(0, safe.removed(), entry.get("prompt").asText() + ": se quitaría algo");
            assertEquals(svg, safe.svg(), entry.get("prompt").asText() + ": no es lo que devolvería el servidor");
            assertFalse(svg.contains("<script") || svg.contains("href") || svg.contains("onload"), "sin scripts ni enlaces");
        }
    }

    @Test
    void laGaleriaTraeLoNecesarioParaMostrarElDibujoComoUnaRespuestaYSinRepetirDescripciones() throws Exception {
        Set<String> prompts = new HashSet<>();
        for (JsonNode e : gallery()) {
            assertTrue(prompts.add(e.get("prompt").asText()), "descripción repetida: " + e.get("prompt"));
            assertTrue(e.hasNonNull("model") && e.get("executionTimeMs").asLong() > 0, "modelo y tiempo medidos");
            assertEquals(2, e.get("stages").size(), "Modelo y Reconstruir SVG");
            assertTrue(e.get("tokens").get("total").asInt() > 0, "tokens medidos");
        }
    }
}
