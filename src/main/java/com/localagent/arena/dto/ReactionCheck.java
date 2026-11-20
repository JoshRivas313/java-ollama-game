package com.localagent.arena.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * La comprobación real que hizo el servidor con la jugada que propuso el modelo: los datos que entraron en la regla y lo que salió.
 * Se enseña tal cual (en JSON) para que se vea que decide una comparación simple, no otra IA.
 */
public record ReactionCheck(Input input, Output output) {

    /**
     * @param action la jugada u objeto propuesto ({@code rayo}, {@code botiquin}…)
     * @param cost   lo que cuesta de energía; null si es un objeto
     * @param bag    cuántos quedan en la mochila; null si es una jugada
     * @param energy la energía de Gemma al decidir
     * @param hp     la vida de Gemma al decidir
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Input(String action, Integer cost, Integer bag, int energy, int hp) {
    }

    /**
     * @param accepted si las reglas la aceptaron
     * @param reason   por qué la frenaron; null si la aceptaron
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Output(boolean accepted, String reason) {
    }
}
