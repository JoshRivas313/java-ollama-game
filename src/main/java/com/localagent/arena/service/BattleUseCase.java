package com.localagent.arena.service;

/** Lo que hace la persona: empezar una batalla, ver cómo va, jugar y ver el marcador. */
public interface BattleUseCase {

    BattleView start();

    /** @throws com.localagent.arena.model.BattleNotFoundException si no hay batalla */
    BattleView current();

    /** Juega la persona; si la jugada no es legal, lanza IllegalMoveException y no cambia nada. */
    BattleView playerMove(String move);

    Scoreboard scoreboard();
}
