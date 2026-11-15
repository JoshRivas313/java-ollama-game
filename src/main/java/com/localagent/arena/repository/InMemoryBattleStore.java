package com.localagent.arena.repository;

import com.localagent.arena.model.Battle;
import com.localagent.arena.service.BattleStorePort;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * La batalla en curso vive en memoria: solo hay una y dura minutos. Lo que sí se guarda en SQLite es el resultado de cada
 * batalla terminada ({@link BattleResultPersistenceAdapter}).
 */
@Component
public class InMemoryBattleStore implements BattleStorePort {

    private final AtomicReference<Battle> current = new AtomicReference<>();
    private final AtomicLong ids = new AtomicLong();

    @Override
    public Optional<Battle> current() {
        return Optional.ofNullable(current.get());
    }

    @Override
    public void save(Battle battle) {
        current.set(battle);
    }

    @Override
    public void clear() {
        current.set(null);
    }

    @Override
    public long nextId() {
        return ids.incrementAndGet();
    }
}
