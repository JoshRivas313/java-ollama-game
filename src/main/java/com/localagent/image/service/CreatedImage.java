package com.localagent.image.service;

import com.localagent.agent.service.Stage;
import com.localagent.common.service.TokenUsage;

import java.util.List;

/**
 * Un dibujo vectorial creado por el modelo y reconstruido por el servidor con elementos permitidos (ver SvgSanitizer).
 *
 * @param svg     el SVG seguro
 * @param removed cuántos elementos o atributos del dibujo original se descartaron por no estar permitidos
 * @param tokens  tokens que consumió el dibujo, medidos por el modelo; null si no los informó
 * @param stages  pasos del servidor con su duración
 */
public record CreatedImage(String svg, String model, int removed, long executionTimeMs, TokenUsage tokens, List<Stage> stages) {
}
