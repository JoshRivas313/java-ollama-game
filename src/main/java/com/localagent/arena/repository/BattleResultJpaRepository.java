package com.localagent.arena.repository;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BattleResultJpaRepository extends JpaRepository<BattleResultEntity, Long> {

    int countByWinner(String winner);
}
