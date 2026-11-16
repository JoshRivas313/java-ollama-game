package com.localagent.arena.service;

import com.localagent.arena.model.Battle;
import com.localagent.arena.model.Fighter;
import com.localagent.arena.model.Move;
import com.localagent.arena.model.Side;
import com.localagent.arena.model.TurnEvent;

import java.util.Arrays;
import java.util.List;

/**
 * La batalla vista por Gemma: lo que devuelve la herramienta getBattleState. Plano y con nombres claros porque lo lee un
 * modelo pequeño. Incluye qué jugadas puede usar ahora y por qué no las demás, pero la decisión sigue siendo suya.
 */
public record GemmaState(boolean battleOver, boolean yourTurn, int round, int yourHp, int yourEnergy, boolean yourShieldUp,
                         int rivalHp, int rivalEnergy, boolean rivalShieldUp, List<MoveOption> moves,
                         List<String> lastEvents, List<ItemOption> bag, History history, WeatherView weather, String nextStep) {

    /** {@code tool} es la herramienta que hace esa jugada: attack, heal o guard. */
    public record MoveOption(String tool, String move, String effect, boolean usable, String reason) {
    }

    /** Un objeto de tu mochila: la herramienta para usarlo es useItem. */
    public record ItemOption(String tool, String item, String effect, int count, boolean usable, String reason) {
    }

    /** El historial de batallas contra esta persona, leído de la base de datos (SQLite). */
    public record History(int yourWins, int rivalWins, String source) {
    }

    public static GemmaState of(Battle b, Scoreboard scoreboard) {
        synchronized (b) {
            Fighter you = b.fighter(Side.GEMMA);
            Fighter rival = b.fighter(Side.PLAYER);
            List<MoveOption> moves = Arrays.stream(Move.values()).map(m -> {
                String reason = b.whyNot(Side.GEMMA, m);
                String tool = switch (m.kind()) {
                    case ATTACK -> "attack";
                    case HEAL -> "heal";
                    case GUARD -> "guard";
                };
                return new MoveOption(tool, m.key(), m.effect(b.weather()), reason == null, reason);
            }).toList();
            List<ItemOption> bag = Arrays.stream(com.localagent.arena.model.Item.values()).map(i -> {
                String reason = b.whyNot(Side.GEMMA, i);
                return new ItemOption("useItem", i.key(), i.effect(), you.count(i), reason == null, reason);
            }).toList();
            History history = new History(scoreboard.gemmaWins(), scoreboard.playerWins(), "SQLite");
            List<TurnEvent> all = b.events();
            List<String> last = all.subList(Math.max(0, all.size() - 3), all.size()).stream().map(TurnEvent::text).toList();
            boolean yourTurn = b.turn() == Side.GEMMA && !b.over();
            // Un modelo pequeño se queda a medias si nadie le dice qué toca después: el estado termina con el siguiente paso.
            String next = b.over() ? "La batalla terminó: no hagas ninguna jugada."
                    : yourTurn ? "Ahora ELIGE una jugada con usable=true y LLÁMALA: attack (move=golpe o rayo), heal, guard o useItem. "
                    + "Todavía no has jugado: describir una jugada no la hace."
                    : "No es tu turno: no hagas ninguna jugada.";
            return new GemmaState(b.over(), yourTurn, b.round(), you.hp(), you.energy(),
                    you.guarding(), rival.hp(), rival.energy(), rival.guarding(), moves, last, bag, history, WeatherView.of(b.weather()), next);
        }
    }
}
