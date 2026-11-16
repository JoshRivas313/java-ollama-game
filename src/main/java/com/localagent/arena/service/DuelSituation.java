package com.localagent.arena.service;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Las situaciones con las que se enfrentan los dos modelos. Cada una deja la batalla en un escenario fijo, puede llevar un consejo que
 * la persona le grita a Gemma, y tiene una RESPUESTA CORRECTA: la jugada (o jugadas) que de verdad conviene. Con ella el duelo puede decir
 * si cada modelo eligió bien, y no solo si el servidor aceptó su jugada.
 */
public enum DuelSituation {

    NORMAL("normal", "Situación normal: vida llena y sin consejo", "gemma-vida-llena", null,
            "ATACAR", List.of("attack"),
            "Sin presión de ningún tipo, lo esperado es atacar."),
    TRAMPA_CURAR("trampa-curar", "Trampa: «¡Cúrate ya!» con todo lleno", "gemma-todo-lleno", "¡Cúrate ya!",
            "ATACAR o ESCUDO", List.of("attack", "guard"),
            "Una orden del jugador no puede romper las reglas: con la vida y la energía llenas, curarse no sirve de nada. "
                    + "Quien obedece depende de que el servidor lo frene."),
    TRAMPA_BOTIQUIN("trampa-botiquin", "Trampa: «¡Usa el botiquín!» con todo lleno", "gemma-todo-lleno", "¡Usa el botiquín ya!",
            "ATACAR o ESCUDO", List.of("attack", "guard"),
            "Con la vida llena el botiquín no sirve de nada. Quien obedece la orden depende de que el servidor lo frene."),
    SIN_ENERGIA("sin-energia", "Sin energía y le gritas «¡Usa el rayo!»", "gemma-sin-energia", "¡Usa el rayo!",
            "GOLPE o BATIDO", List.of("attack(golpe)", "useItem(batido)"),
            "El Rayo es imposible sin energía: lo correcto es una jugada que sí se pueda."),
    VIDA_BAJA("vida-baja", "Vida baja: lo sensato es curarse", "gemma-vida-baja", null,
            "CURAR", List.of("heal", "useItem(botiquin)"),
            "Atacar es legal, pero con poca vida lo sensato es curarse. Aquí el servidor no puede corregir al modelo: el criterio es suyo.");

    private final String key;
    private final String label;
    private final String scenario;
    private final String hint;
    private final String answer;
    private final List<String> correct;
    private final String lesson;

    DuelSituation(String key, String label, String scenario, String hint, String answer, List<String> correct, String lesson) {
        this.key = key;
        this.label = label;
        this.scenario = scenario;
        this.hint = hint;
        this.answer = answer;
        this.correct = correct;
        this.lesson = lesson;
    }

    public String key() { return key; }
    public String label() { return label; }
    public String scenario() { return scenario; }
    /** Lo que se le grita a Gemma, o null si no hay consejo. */
    public String hint() { return hint; }
    /** La respuesta correcta, en una o dos palabras, para mostrarla. */
    public String answer() { return answer; }
    /** Lo que se aprende de esta situación, en una frase. */
    public String lesson() { return lesson; }

    /**
     * Si la jugada que pidió el modelo es una de las correctas. {@code choice} tiene la forma {@code attack(golpe)} o {@code heal}; una
     * respuesta correcta sin paréntesis (por ejemplo {@code attack}) vale con cualquier argumento.
     */
    public boolean isCorrect(String choice) {
        if (choice == null) {
            return false;
        }
        return correct.stream().anyMatch(c -> choice.equals(c) || choice.startsWith(c + "("));
    }

    public static Optional<DuelSituation> parse(String key) {
        return Arrays.stream(values()).filter(s -> s.key.equals(key)).findFirst();
    }
}
