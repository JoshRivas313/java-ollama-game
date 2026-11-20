package com.localagent.arena.service;

import com.localagent.arena.dto.Scoreboard;
import com.localagent.arena.model.BattleRecord;

/** Persistencia de las batallas terminadas (SQLite). */
public interface BattleResultPort {

    void save(BattleRecord record);

    Scoreboard scoreboard();
}
