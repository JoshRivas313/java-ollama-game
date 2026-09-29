package com.localagent.application.dto;

import java.util.List;

/**
 * Un caso de prueba: qué se le pregunta al agente y qué tools debería (y solo debería) usar.
 * Una lista vacía en {@code expectedTools} significa "no debería usar ninguna tool".
 */
public record EvaluationCase(String name, String prompt, List<String> expectedTools) {
}
