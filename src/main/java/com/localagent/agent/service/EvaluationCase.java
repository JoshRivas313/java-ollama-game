package com.localagent.agent.service;

import java.util.List;

/**
 * Un caso de prueba: qué se le pregunta al agente y qué tools debería (y solo debería) usar.
 * Una lista vacía en {@code expectedTools} significa "no debería usar ninguna tool".
 *
 * @param scenario situación en la que se deja el mundo antes del caso (puede ser null); ver {@link EvaluationScenarioPort}
 */
public record EvaluationCase(String name, String prompt, List<String> expectedTools, String scenario) {

    public EvaluationCase(String name, String prompt, List<String> expectedTools) {
        this(name, prompt, expectedTools, null);
    }
}
