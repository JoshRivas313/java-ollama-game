package com.localagent.agent.service;

/**
 * Deja el mundo en una situación conocida antes de cada caso de evaluación (por ejemplo, «Gemma con la vida llena»), para
 * que repetir un caso sea comparable. Cada aplicación aporta sus escenarios.
 */
public interface EvaluationScenarioPort {

    /** @throws IllegalArgumentException si el escenario no existe */
    void prepare(String scenario);

    /** Se llama una vez al terminar toda la evaluación: deja el mundo como estaba antes de empezar. */
    default void finish() {
    }
}
