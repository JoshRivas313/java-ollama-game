package com.localagent.arena.service;

import com.localagent.arena.model.Battle;

import java.util.Optional;

/** Dónde vive la batalla en curso. Solo hay una a la vez: es una demostración en una laptop. */
public interface BattleStorePort {

    Optional<Battle> current();

    void save(Battle battle);

    long nextId();
}
