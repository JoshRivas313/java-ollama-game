package com.localagent.arena.service.impl;

import com.localagent.arena.model.Battle;
import com.localagent.arena.model.Side;

import java.time.Clock;
import java.time.LocalDateTime;
import com.localagent.arena.model.BattleRecord;
import com.localagent.arena.service.BattleResultPort;

/** Guarda el resultado una sola vez, justo cuando la batalla termina. Las batallas de prueba (los escenarios de la evaluación) no cuentan como partida. */
public final class BattleRecorder {

    private BattleRecorder() {
    }

    public static void recordIfOver(Battle battle, BattleResultPort results, Clock clock) {
        if (!battle.over() || battle.practice()) {
            return;
        }
        results.save(new BattleRecord(battle.winner().name(), battle.round(), battle.fighter(Side.PLAYER).hp(),
                battle.fighter(Side.GEMMA).hp(), LocalDateTime.now(clock)));
    }
}
