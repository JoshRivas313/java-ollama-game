package com.localagent.arena.service;

import com.localagent.arena.dto.BattleView;
import com.localagent.arena.dto.Scoreboard;

/** Lo que hace la persona: empezar una batalla, ver cómo va, jugar y ver el marcador. */
public interface BattleUseCase {

    BattleView start();

    /** @throws com.localagent.arena.model.BattleNotFoundException si no hay batalla */
    BattleView current();

    /** Juega la persona; si la jugada no es legal, lanza IllegalMoveException y no cambia nada. */
    BattleView playerMove(String move);

    /** Usa la persona un objeto de su mochila; si no se puede, lanza IllegalMoveException y no cambia nada. */
    BattleView playerItem(String item);

    Scoreboard scoreboard();
}
