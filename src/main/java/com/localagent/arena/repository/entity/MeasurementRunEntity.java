package com.localagent.arena.repository.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Una repetición de una evaluación (tabla {@code measurement_runs}). Se guarda una vez y no se modifica. */
@Entity
@Table(name = "measurement_runs")
public class MeasurementRunEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    // En SQLite solo "integer primary key" es alias del rowid (autoincremento); con "bigint" el id quedaría nulo.
    @JdbcTypeCode(SqlTypes.INTEGER)
    private Long id;

    @Column(nullable = false)
    private String batch;

    @Column(nullable = false)
    private String model;

    @Column(name = "case_name", nullable = false)
    private String caseName;

    @Column(name = "run_index", nullable = false)
    private int runIndex;

    @Column(name = "expected_tools", nullable = false)
    private String expectedTools;

    @Column(name = "actual_tools", nullable = false)
    private String actualTools;

    @Column(nullable = false)
    private String verdict;

    @Column(nullable = false)
    private int correct;

    @Column(name = "duration_ms", nullable = false)
    private int durationMs;

    private String error;

    private String answer;

    @Column(nullable = false)
    private String source;

    protected MeasurementRunEntity() {
    }

    public MeasurementRunEntity(String batch, String model, String caseName, int runIndex, String expectedTools, String actualTools,
                                String verdict, boolean correct, int durationMs, String error, String answer, String source) {
        this.batch = batch;
        this.model = model;
        this.caseName = caseName;
        this.runIndex = runIndex;
        this.expectedTools = expectedTools;
        this.actualTools = actualTools;
        this.verdict = verdict;
        this.correct = correct ? 1 : 0;
        this.durationMs = durationMs;
        this.error = error;
        this.answer = answer;
        this.source = source;
    }

    public Long getId() { return id; }
    public String getBatch() { return batch; }
    public String getModel() { return model; }
    public String getCaseName() { return caseName; }
    public int getRunIndex() { return runIndex; }
    public String getExpectedTools() { return expectedTools; }
    public String getActualTools() { return actualTools; }
    public String getVerdict() { return verdict; }
    public boolean isCorrect() { return correct == 1; }
    public int getDurationMs() { return durationMs; }
    public String getError() { return error; }
    public String getAnswer() { return answer; }
    public String getSource() { return source; }
}
