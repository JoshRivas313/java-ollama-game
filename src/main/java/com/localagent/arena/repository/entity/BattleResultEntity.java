package com.localagent.arena.repository.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

@Entity
@Table(name = "battle_results")
public class BattleResultEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    // En SQLite solo "integer primary key" es alias del rowid (autoincremento); con "bigint" el id quedaría nulo.
    @JdbcTypeCode(SqlTypes.INTEGER)
    private Long id;

    @Column(nullable = false)
    private String winner;

    @Column(nullable = false)
    private int rounds;

    @Column(name = "player_hp", nullable = false)
    private int playerHp;

    @Column(name = "gemma_hp", nullable = false)
    private int gemmaHp;

    @Column(name = "finished_at", nullable = false)
    private LocalDateTime finishedAt;

    protected BattleResultEntity() {
    }

    public BattleResultEntity(String winner, int rounds, int playerHp, int gemmaHp, LocalDateTime finishedAt) {
        this.winner = winner;
        this.rounds = rounds;
        this.playerHp = playerHp;
        this.gemmaHp = gemmaHp;
        this.finishedAt = finishedAt;
    }

    public Long getId() { return id; }
    public String getWinner() { return winner; }
    public int getRounds() { return rounds; }
    public int getPlayerHp() { return playerHp; }
    public int getGemmaHp() { return gemmaHp; }
    public LocalDateTime getFinishedAt() { return finishedAt; }
}
