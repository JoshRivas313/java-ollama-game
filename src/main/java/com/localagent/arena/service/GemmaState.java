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
                         List<String> lastEvents) {

    /** {@code tool} es la herramienta que hace esa jugada: attack, heal o guard. */
    public record MoveOption(String tool, String move, String effect, boolean usable, String reason) {
    }

    public static GemmaState of(Battle b) {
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
                return new MoveOption(tool, m.key(), m.effect(), reason == null, reason);
            }).toList();
            List<TurnEvent> all = b.events();
            List<String> last = all.subList(Math.max(0, all.size() - 3), all.size()).stream().map(TurnEvent::text).toList();
            return new GemmaState(b.over(), b.turn() == Side.GEMMA && !b.over(), b.round(), you.hp(), you.energy(),
                    you.guarding(), rival.hp(), rival.energy(), rival.guarding(), moves, last);
        }
    }
}
