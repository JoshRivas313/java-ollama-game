package com.localagent.arena.model;

import com.localagent.common.model.DomainException;

public class EvaluationNotFoundException extends DomainException {
    public EvaluationNotFoundException(String batch) {
        super("No hay ninguna evaluación guardada con la clave «" + batch + "».");
    }
}
