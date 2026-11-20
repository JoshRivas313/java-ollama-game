package com.localagent.arena.repository;

import com.localagent.arena.repository.entity.BattleResultEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BattleResultJpaRepository extends JpaRepository<BattleResultEntity, Long> {

    int countByWinner(String winner);
}
