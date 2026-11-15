package com.localagent.arena.model;

/** Un luchador: vida, energía y escudo. Las reglas de cada jugada viven aquí y en {@link Battle}. */
public final class Fighter {

    public static final int MAX_HP = 100;
    public static final int MAX_ENERGY = 50;
    public static final int START_ENERGY = 30;
    public static final int ENERGY_PER_TURN = 10;

    private final String name;
    private int hp;
    private int energy;
    private boolean guarding;

    public Fighter(String name, int hp, int energy) {
        this.name = name;
        this.hp = Math.max(0, Math.min(MAX_HP, hp));
        this.energy = Math.max(0, Math.min(MAX_ENERGY, energy));
    }

    public String name() { return name; }
    public int hp() { return hp; }
    public int energy() { return energy; }
    public boolean guarding() { return guarding; }
    public boolean defeated() { return hp <= 0; }

    /** Por qué NO se puede usar la jugada ahora, o null si se puede. */
    public String whyNot(Move move) {
        if (move.energyCost() > energy) {
            return "No hay energía suficiente para %s: cuesta %d y solo hay %d".formatted(move.label(), move.energyCost(), energy);
        }
        if (move == Move.CURAR && hp >= MAX_HP) {
            return "La vida ya está completa (%d/%d): curar no sirve de nada".formatted(hp, MAX_HP);
        }
        if (move == Move.ESCUDO && guarding) {
            return "El escudo ya está levantado";
        }
        return null;
    }

    void spend(Move move) {
        energy -= move.energyCost();
    }

    /** Recibe un golpe; el escudo lo reduce a la mitad y se gasta. Devuelve el daño real. */
    int takeHit(int damage) {
        int real = guarding ? damage / 2 : damage;
        guarding = false;
        hp = Math.max(0, hp - real);
        return real;
    }

    int heal(int amount) {
        int before = hp;
        hp = Math.min(MAX_HP, hp + amount);
        return hp - before;
    }

    void raiseGuard() {
        guarding = true;
    }

    /** Al empezar su turno el escudo anterior caduca y recupera energía. */
    void startTurn() {
        guarding = false;
        energy = Math.min(MAX_ENERGY, energy + ENERGY_PER_TURN);
    }
}
