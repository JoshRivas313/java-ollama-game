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
                         List<String> lastEvents, String nextStep) {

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
            boolean yourTurn = b.turn() == Side.GEMMA && !b.over();
            // Un modelo pequeño se queda a medias si nadie le dice qué toca después: el estado termina con el siguiente paso.
            String next = b.over() ? "La batalla terminó: no hagas ninguna jugada."
                    : yourTurn ? "Ahora ELIGE una jugada con usable=true y LLÁMALA: attack (move=golpe o rayo), heal o guard. "
                    + "Todavía no has jugado: describir una jugada no la hace."
                    : "No es tu turno: no hagas ninguna jugada.";
            return new GemmaState(b.over(), yourTurn, b.round(), you.hp(), you.energy(),
                    you.guarding(), rival.hp(), rival.energy(), rival.guarding(), moves, last, next);
        }
    }
}
