package com.localagent.application.dto;

/**
 * Un dibujo vectorial creado por el modelo y reconstruido por el servidor con elementos permitidos (ver SvgSanitizer).
 *
 * @param svg     el SVG seguro
 * @param removed cuántos elementos o atributos del dibujo original se descartaron por no estar permitidos
 */
public record CreatedImage(String svg, String model, int removed, long executionTimeMs) {
}
