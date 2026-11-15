package com.localagent.arena.model;

/** Quién juega: la persona o Gemma. */
public enum Side {
    PLAYER("Tú"),
    GEMMA("Gemma");

    private final String label;

    Side(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public Side other() {
        return this == PLAYER ? GEMMA : PLAYER;
    }
}
