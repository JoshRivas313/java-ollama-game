package com.localagent.arena.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Una batalla por turnos entre la persona y Gemma. Aquí están TODAS las reglas: quién puede jugar, qué jugadas son legales
 * y qué efecto tienen. Gemma solo propone una jugada (con una herramienta); este objeto decide si se puede y qué pasa.
 *
 * <p>Es el único estado mutable del juego y lo tocan dos hilos (la petición de la persona y la herramienta que ejecuta
 * Gemma), por eso sus métodos están sincronizados.
 */
public final class Battle {

    private final long id;
    private final Fighter player;
    private final Fighter gemma;
    private final List<TurnEvent> events = new ArrayList<>();
    private Side turn = Side.PLAYER;
    private BattleStatus status = BattleStatus.IN_PROGRESS;
    private int round = 1;
    private final boolean weatherOn;
    /** Una batalla de prueba (un escenario fijo): sirve para medir a Gemma y NO cuenta como partida: no se guarda en el historial ni en el marcador. */
    private final boolean practice;

    private Battle(long id, Fighter player, Fighter gemma, Side turn, boolean weatherOn, boolean practice) {
        this.weatherOn = weatherOn;
        this.practice = practice;
        this.id = id;
        this.player = player;
        this.gemma = gemma;
        this.turn = turn;
    }

    /** Una batalla nueva sin clima: vida completa, energía inicial y empieza la persona. */
    public static Battle start(long id) {
        return new Battle(id, new Fighter(Side.PLAYER.label(), Fighter.MAX_HP, Fighter.START_ENERGY),
                new Fighter(Side.GEMMA.label(), Fighter.MAX_HP, Fighter.START_ENERGY), Side.PLAYER, false, false);
    }

    /** La batalla del juego: como {@link #start} pero el clima cambia cada tres rondas. */
    public static Battle startWithWeather(long id) {
        return new Battle(id, new Fighter(Side.PLAYER.label(), Fighter.MAX_HP, Fighter.START_ENERGY),
                new Fighter(Side.GEMMA.label(), Fighter.MAX_HP, Fighter.START_ENERGY), Side.PLAYER, true, false);
    }

    /** Una situación concreta de una partida (para tests y para retomar un estado). Cuenta como partida: su resultado se guarda. */
    public static Battle of(long id, Side turn, int playerHp, int playerEnergy, int gemmaHp, int gemmaEnergy) {
        return new Battle(id, new Fighter(Side.PLAYER.label(), playerHp, playerEnergy),
                new Fighter(Side.GEMMA.label(), gemmaHp, gemmaEnergy), turn, false, false);
    }

    /**
     * Un escenario fijo para MEDIR a Gemma las veces que haga falta (la evaluación, «Medir ahora»). Es una batalla de prueba: no cuenta como
     * partida, así que ni su resultado se guarda en el historial ni toca el marcador.
     */
    public static Battle scenario(long id, Side turn, int playerHp, int playerEnergy, int gemmaHp, int gemmaEnergy) {
        return new Battle(id, new Fighter(Side.PLAYER.label(), playerHp, playerEnergy),
                new Fighter(Side.GEMMA.label(), gemmaHp, gemmaEnergy), turn, false, true);
    }

    public synchronized long id() { return id; }
    public boolean practice() { return practice; }
    public synchronized Side turn() { return turn; }
    public synchronized BattleStatus status() { return status; }
    public synchronized int round() { return round; }
    public synchronized boolean over() { return status != BattleStatus.IN_PROGRESS; }
    public synchronized List<TurnEvent> events() { return List.copyOf(events); }

    /** El clima de la ronda actual (despejado si la batalla no lo usa). */
    public synchronized Weather weather() {
        return weatherOn ? Weather.forRound(id, round) : Weather.DESPEJADO;
    }

    public synchronized Fighter fighter(Side side) {
        return side == Side.PLAYER ? player : gemma;
    }

    /** Quién ganó, o null si sigue en curso. */
    public synchronized Side winner() {
        return switch (status) {
            case PLAYER_WON -> Side.PLAYER;
            case GEMMA_WON -> Side.GEMMA;
            case IN_PROGRESS -> null;
        };
    }

    /** Por qué {@code side} NO puede hacer esa jugada ahora, o null si puede. */
    public synchronized String whyNot(Side side, Move move) {
        if (over()) {
            return "La batalla ya terminó";
        }
        if (side != turn) {
            return side == Side.GEMMA ? "Todavía no es el turno de Gemma" : "No es el turno: ya hiciste tu jugada, espera al siguiente";
        }
        return fighter(side).whyNot(move);
    }

    /** Aplica la jugada o lanza {@link IllegalMoveException} sin cambiar nada. */
    public synchronized TurnEvent play(Side side, Move move) {
        String reason = whyNot(side, move);
        if (reason != null) {
            throw new IllegalMoveException(reason);
        }
        Fighter actor = fighter(side);
        Fighter target = fighter(side.other());
        actor.spend(move);
        Weather weather = weather();
        int power = move.power() + weather.bonus(move);
        int amount = 0;
        String text;
        switch (move.kind()) {
            case ATTACK -> {
                amount = target.takeHit(power);
                text = "%s usa %s: %d de daño a %s".formatted(side.label(), move.label(), amount, side.other().label());
                if (amount < power) {
                    text += " (el escudo absorbió la mitad)";
                }
            }
            case HEAL -> {
                amount = actor.heal(power);
                text = "%s usa %s: recupera %d de vida".formatted(side.label(), move.label(), amount);
            }
            default -> {
                actor.raiseGuard();
                text = "%s levanta el escudo: el próximo golpe hará la mitad".formatted(side.label());
            }
        }
        if (weather.bonus(move) != 0) {
            text += " (" + weather.label() + ": " + weather.effect() + ")";
        }
        if (target.defeated()) {
            status = side == Side.PLAYER ? BattleStatus.PLAYER_WON : BattleStatus.GEMMA_WON;
            text += ". ¡%s gana la batalla!".formatted(side.label());
        }
        TurnEvent event = new TurnEvent(round, side, move, null, amount, false, text);
        events.add(event);
        if (!over()) {
            passTurn();
        }
        return event;
    }

    /** Por qué {@code side} NO puede usar ese objeto ahora, o null si puede. */
    public synchronized String whyNot(Side side, Item item) {
        if (over()) {
            return "La batalla ya terminó";
        }
        if (side != turn) {
            return side == Side.GEMMA ? "Todavía no es el turno de Gemma" : "No es el turno: ya hiciste tu jugada, espera al siguiente";
        }
        return fighter(side).whyNot(item);
    }

    /** Usa un objeto de la mochila (gasta el turno) o lanza {@link IllegalMoveException} sin cambiar nada. */
    public synchronized TurnEvent useItem(Side side, Item item) {
        String reason = whyNot(side, item);
        if (reason != null) {
            throw new IllegalMoveException(reason);
        }
        int gained = fighter(side).use(item);
        String text = "%s usa %s: recupera %d de %s".formatted(side.label(), item.label(), gained, item.kind() == Item.Kind.HEAL ? "vida" : "energía");
        TurnEvent event = new TurnEvent(round, side, null, item, gained, false, text);
        events.add(event);
        passTurn();
        return event;
    }

    /** El turno se pierde sin jugar (por ejemplo, el modelo no eligió ninguna jugada válida). */
    public synchronized TurnEvent skip(Side side, String reason) {
        if (over() || side != turn) {
            throw new IllegalMoveException(over() ? "La batalla ya terminó" : "No es el turno de " + side.label());
        }
        TurnEvent event = new TurnEvent(round, side, null, null, 0, true, "%s pierde el turno: %s".formatted(side.label(), reason));
        events.add(event);
        passTurn();
        return event;
    }

    private void passTurn() {
        turn = turn.other();
        fighter(turn).startTurn(weather().energyBonus());
        if (turn == Side.PLAYER) {
            round++;
        }
    }
}
