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
@Table(name = "measurements")
public class MeasurementEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    // En SQLite solo "integer primary key" es alias del rowid (autoincremento); con "bigint" el id quedaría nulo.
    @JdbcTypeCode(SqlTypes.INTEGER)
    private Long id;

    @Column(nullable = false)
    private String batch;

    @Column(name = "measured_at", nullable = false)
    private LocalDateTime measuredAt;

    @Column(nullable = false)
    private String model;

    @Column(name = "case_name", nullable = false)
    private String caseName;

    @Column(nullable = false)
    private int runs;

    @Column(nullable = false)
    private int correct;

    @Column(name = "avg_ms", nullable = false)
    private int avgMs;

    protected MeasurementEntity() {
    }

    public MeasurementEntity(String batch, LocalDateTime measuredAt, String model, String caseName, int runs, int correct, int avgMs) {
        this.batch = batch;
        this.measuredAt = measuredAt;
        this.model = model;
        this.caseName = caseName;
        this.runs = runs;
        this.correct = correct;
        this.avgMs = avgMs;
    }

    public Long getId() { return id; }
    public String getBatch() { return batch; }
    public LocalDateTime getMeasuredAt() { return measuredAt; }
    public String getModel() { return model; }
    public String getCaseName() { return caseName; }
    public int getRuns() { return runs; }
    public int getCorrect() { return correct; }
    public int getAvgMs() { return avgMs; }
}
