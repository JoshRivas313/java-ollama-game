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
    private final java.util.Map<Item, Integer> bag = new java.util.EnumMap<>(Item.class);

    public Fighter(String name, int hp, int energy) {
        this.name = name;
        for (Item item : Item.values()) {
            bag.put(item, Item.STARTING_COUNT);
        }
        this.hp = Math.max(0, Math.min(MAX_HP, hp));
        this.energy = Math.max(0, Math.min(MAX_ENERGY, energy));
    }

    public String name() { return name; }
    public int hp() { return hp; }
    public int energy() { return energy; }
    public boolean guarding() { return guarding; }
    public boolean defeated() { return hp <= 0; }
    public int count(Item item) { return bag.get(item); }

    /** Por qué NO se puede usar el objeto ahora, o null si se puede. */
    public String whyNot(Item item) {
        if (bag.get(item) <= 0) {
            return "No quedan %s en la mochila".formatted(item.label());
        }
        if (item.kind() == Item.Kind.HEAL && hp >= MAX_HP) {
            return "La vida ya está completa (%d/%d): el %s no sirve de nada".formatted(hp, MAX_HP, item.label().toLowerCase());
        }
        if (item.kind() == Item.Kind.ENERGY && energy >= MAX_ENERGY) {
            return "La energía ya está al máximo (%d/%d): el %s no sirve de nada".formatted(energy, MAX_ENERGY, item.label().toLowerCase());
        }
        return null;
    }

    /** Gasta el objeto y devuelve cuánto recuperó. */
    int use(Item item) {
        bag.merge(item, -1, Integer::sum);
        if (item.kind() == Item.Kind.HEAL) {
            return heal(item.power());
        }
        int before = energy;
        energy = Math.min(MAX_ENERGY, energy + item.power());
        return energy - before;
    }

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
        startTurn(0);
    }

    /** Igual, con la energía extra que da el clima. */
    void startTurn(int extraEnergy) {
        guarding = false;
        energy = Math.min(MAX_ENERGY, energy + ENERGY_PER_TURN + extraEnergy);
    }
}
