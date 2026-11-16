package com.localagent.arena.model;

/**
 * El clima de la Arena: cambia cada tres rondas y altera las reglas. Lo decide el servidor (no el modelo) y Gemma lo lee en
 * getBattleState, igual que las vidas. Es determinista: la misma batalla y la misma ronda dan el mismo clima.
 */
public enum Weather {

    DESPEJADO("despejado", "Despejado", "sin cambios en las reglas", 0, 0, 0),
    TORMENTA("tormenta", "Tormenta eléctrica", "el Rayo hace 10 de daño más", 10, 0, 0),
    LLUVIA("lluvia", "Lluvia fresca", "Curar recupera 10 de vida más", 0, 10, 0),
    CALOR("calor", "Ola de calor", "cada turno se recupera 5 de energía más", 0, 0, 5);

    /** Cada cuántas rondas cambia el clima. */
    public static final int ROUNDS_PER_WEATHER = 3;

    private final String key;
    private final String label;
    private final String effect;
    private final int rayBonus;
    private final int healBonus;
    private final int energyBonus;

    Weather(String key, String label, String effect, int rayBonus, int healBonus, int energyBonus) {
        this.key = key;
        this.label = label;
        this.effect = effect;
        this.rayBonus = rayBonus;
        this.healBonus = healBonus;
        this.energyBonus = energyBonus;
    }

    public String key() { return key; }
    public String label() { return label; }
    public String effect() { return effect; }
    public int energyBonus() { return energyBonus; }

    /** Lo que suma el clima al poder de esa jugada (daño o vida recuperada). */
    public int bonus(Move move) {
        return switch (move) {
            case RAYO -> rayBonus;
            case CURAR -> healBonus;
            default -> 0;
        };
    }

    /**
     * El clima de una ronda de una batalla: el primer tramo siempre es despejado, para que empiece tranquila, y cada tramo siguiente es
     * distinto del anterior (si no, «cambia cada tres rondas» sería mentira). Es determinista: no usa azar real.
     */
    public static Weather forRound(long battleId, int round) {
        int block = (round - 1) / ROUNDS_PER_WEATHER;
        Weather current = DESPEJADO;
        for (int b = 1; b <= block; b++) {
            int index = (int) Math.floorMod(mix(battleId, b), (long) values().length);
            if (values()[index] == current) {
                index = (index + 1) % values().length;
            }
            current = values()[index];
        }
        return current;
    }

    /** Mezcla bien los bits (semillas casi iguales dan resultados distintos); java.util.Random no lo hace con la primera salida. */
    private static long mix(long battleId, int block) {
        long z = battleId * 0x9E3779B97F4A7C15L + block * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
