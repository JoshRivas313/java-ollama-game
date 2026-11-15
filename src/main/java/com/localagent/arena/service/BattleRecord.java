package com.localagent.arena.service;

import java.time.LocalDateTime;

/** Lo que se guarda de una batalla terminada. */
public record BattleRecord(String winner, int rounds, int playerHp, int gemmaHp, LocalDateTime finishedAt) {
}
