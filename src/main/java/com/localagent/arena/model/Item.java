package com.localagent.arena.model;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;

/** Los objetos de la mochila. Usar uno gasta el turno (como en los juegos de batalla) y no cuesta energía. */
public enum Item {

    BOTIQUIN("botiquin", "Botiquín", Kind.HEAL, 40),
    BATIDO("batido", "Batido de energía", Kind.ENERGY, 25);

    public enum Kind { HEAL, ENERGY }

    /** Cuántos de cada objeto lleva cada luchador al empezar. */
    public static final int STARTING_COUNT = 2;

    private final String key;
    private final String label;
    private final Kind kind;
    private final int power;

    Item(String key, String label, Kind kind, int power) {
        this.key = key;
        this.label = label;
        this.kind = kind;
        this.power = power;
    }

    public String key() { return key; }
    public String label() { return label; }
    public Kind kind() { return kind; }
    public int power() { return power; }

    public String effect() {
        return kind == Kind.HEAL ? "recupera " + power + " de vida (no con la vida completa)"
                : "recupera " + power + " de energía (no con la energía al máximo)";
    }

    /** Acepta «Botiquín», «botiquin », «BATIDO»… sin importar mayúsculas, espacios ni tildes. */
    public static Optional<Item> parse(String text) {
        if (text == null) {
            return Optional.empty();
        }
        String plain = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).strip();
        for (Item i : values()) {
            if (i.key.equals(plain)) {
                return Optional.of(i);
            }
        }
        return Optional.empty();
    }
}
