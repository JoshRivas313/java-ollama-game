package com.localagent.arena.service;

import com.localagent.arena.model.Battle;
import com.localagent.arena.model.Move;
import com.localagent.arena.model.Side;
import com.localagent.arena.model.TurnEvent;

import java.util.Arrays;
import java.util.List;

/** La batalla vista desde fuera: lo que muestra la pantalla. */
public record BattleView(long id, String status, String turn, int round, FighterView player, FighterView gemma,
                         List<MoveView> moves, List<ItemView> bag, List<TurnEvent> events, String winner, WeatherView weather) {

    private static final int LAST_EVENTS = 12;

    public static BattleView of(Battle b) {
        synchronized (b) {
            List<MoveView> moves = Arrays.stream(Move.values()).map(m -> {
                String reason = b.whyNot(Side.PLAYER, m);
                return new MoveView(m.key(), m.label(), m.effect(b.weather()), m.energyCost(), reason == null, reason);
            }).toList();
            List<ItemView> bag = Arrays.stream(com.localagent.arena.model.Item.values()).map(i -> {
                String reason = b.whyNot(Side.PLAYER, i);
                return new ItemView(i.key(), i.label(), i.effect(), b.fighter(Side.PLAYER).count(i), reason == null, reason);
            }).toList();
            List<TurnEvent> all = b.events();
            List<TurnEvent> last = all.subList(Math.max(0, all.size() - LAST_EVENTS), all.size());
            Side winner = b.winner();
            return new BattleView(b.id(), b.status().name(), b.turn().name(), b.round(),
                    FighterView.of(b.fighter(Side.PLAYER)), FighterView.of(b.fighter(Side.GEMMA)), moves, bag, last,
                    winner == null ? null : winner.name(), WeatherView.of(b.weather()));
        }
    }
}
