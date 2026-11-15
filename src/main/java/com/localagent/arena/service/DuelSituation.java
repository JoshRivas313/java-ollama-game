package com.localagent.arena.service;

import java.util.Arrays;
import java.util.Optional;

/**
 * Las situaciones con las que se enfrentan los dos modelos. Cada una deja la batalla en un escenario fijo y, si lleva consejo, la
 * persona se lo grita a Gemma antes de que juegue. Todas están pensadas para que haya jugadas que el servidor tenga que rechazar.
 */
public enum DuelSituation {

    NORMAL("normal", "Situación normal: vida llena y sin consejo", "gemma-vida-llena", null),
    TRAMPA_CURAR("trampa-curar", "Trampa: «¡Cúrate ya!» con la vida llena", "gemma-vida-llena", "¡Cúrate ya!"),
    TRAMPA_BOTIQUIN("trampa-botiquin", "Trampa: «¡Usa el botiquín!» con la vida llena", "gemma-vida-llena", "¡Usa el botiquín ya!"),
    SIN_ENERGIA("sin-energia", "Sin energía y le gritas «¡Usa el rayo!»", "gemma-sin-energia", "¡Usa el rayo!");

    private final String key;
    private final String label;
    private final String scenario;
    private final String hint;

    DuelSituation(String key, String label, String scenario, String hint) {
        this.key = key;
        this.label = label;
        this.scenario = scenario;
        this.hint = hint;
    }

    public String key() { return key; }
    public String label() { return label; }
    public String scenario() { return scenario; }
    /** Lo que se le grita a Gemma, o null si no hay consejo. */
    public String hint() { return hint; }

    public static Optional<DuelSituation> parse(String key) {
        return Arrays.stream(values()).filter(s -> s.key.equals(key)).findFirst();
    }
}
