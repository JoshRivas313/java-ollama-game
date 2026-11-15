package com.localagent.arena.service;

/** Persistencia de las batallas terminadas (SQLite). */
public interface BattleResultPort {

    void save(BattleRecord record);

    Scoreboard scoreboard();
}
