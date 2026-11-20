package com.localagent.arena.model;

import com.localagent.common.model.DomainException;

import java.util.List;

/** Una evaluación que no se puede guardar: está incompleta, no cuadra consigo misma o ya estaba guardada. */
public class InvalidEvaluationException extends DomainException {

    private final List<String> problems;

    public InvalidEvaluationException(List<String> problems) {
        super("La evaluación no se puede importar: " + String.join(" · ", problems));
        this.problems = List.copyOf(problems);
    }

    public List<String> problems() {
        return problems;
    }
}
