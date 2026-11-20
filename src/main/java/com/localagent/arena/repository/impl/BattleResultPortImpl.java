package com.localagent.arena.repository.impl;

import com.localagent.arena.repository.entity.BattleResultEntity;
import com.localagent.arena.model.BattleRecord;
import com.localagent.arena.service.BattleResultPort;
import com.localagent.arena.dto.Scoreboard;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import com.localagent.arena.repository.BattleResultJpaRepository;

@Component
public class BattleResultPortImpl implements BattleResultPort {

    private final BattleResultJpaRepository repository;

    public BattleResultPortImpl(BattleResultJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public void save(BattleRecord record) {
        repository.save(new BattleResultEntity(record.winner(), record.rounds(), record.playerHp(), record.gemmaHp(),
                record.finishedAt()));
    }

    @Override
    @Transactional(readOnly = true)
    public Scoreboard scoreboard() {
        return new Scoreboard(repository.countByWinner("PLAYER"), repository.countByWinner("GEMMA"));
    }
}
