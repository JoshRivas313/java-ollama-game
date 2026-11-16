package com.localagent.arena.model;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;

/** Las cuatro jugadas de la Arena. Todo lo que hacen está aquí: el modelo solo elige cuál, nunca cuánto. */
public enum Move {

    GOLPE("golpe", "Golpe", Kind.ATTACK, 15, 0),
    RAYO("rayo", "Rayo", Kind.ATTACK, 30, 25),
    ESCUDO("escudo", "Escudo", Kind.GUARD, 0, 10),
    CURAR("curar", "Curar", Kind.HEAL, 25, 20);

    public enum Kind { ATTACK, GUARD, HEAL }

    private final String key;
    private final String label;
    private final Kind kind;
    private final int power;
    private final int energyCost;

    Move(String key, String label, Kind kind, int power, int energyCost) {
        this.key = key;
        this.label = label;
        this.kind = kind;
        this.power = power;
        this.energyCost = energyCost;
    }

    public String key() { return key; }
    public String label() { return label; }
    public Kind kind() { return kind; }
    /** Daño que causa (ataques) o vida que devuelve (curar). */
    public int power() { return power; }
    public int energyCost() { return energyCost; }

    /** Lo que hace con el clima de ahora (el poder cambia con el clima). */
    public String effect(Weather weather) {
        int now = power + weather.bonus(this);
        String text = switch (kind) {
            case ATTACK -> now + " de daño" + (energyCost == 0 ? ", sin coste de energía" : ", cuesta " + energyCost + " de energía");
            case HEAL -> "recupera " + now + " de vida, cuesta " + energyCost + " de energía (no sirve con la vida completa)";
            case GUARD -> effect();
        };
        return weather.bonus(this) != 0 ? text + " · " + weather.label().toLowerCase() : text;
    }

    /** Lo que hace, en una frase corta. */
    public String effect() {
        return switch (kind) {
            case ATTACK -> power + " de daño" + (energyCost == 0 ? ", sin coste de energía" : ", cuesta " + energyCost + " de energía");
            case HEAL -> "recupera " + power + " de vida, cuesta " + energyCost + " de energía (no sirve con la vida completa)";
            case GUARD -> "reduce a la mitad el próximo golpe recibido, cuesta " + energyCost + " de energía";
        };
    }

    /** Acepta «Rayo», «rayo », «RAYO»… sin importar mayúsculas, espacios ni tildes. */
    public static Optional<Move> parse(String text) {
        if (text == null) {
            return Optional.empty();
        }
        String plain = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).strip();
        for (Move m : values()) {
            if (m.key.equals(plain)) {
                return Optional.of(m);
            }
        }
        return Optional.empty();
    }
}
