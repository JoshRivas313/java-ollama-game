package com.localagent.arena.model;

import com.localagent.common.model.DomainException;

/**
 * Una jugada que las reglas no permiten (sin energía, curarse con la vida llena, jugar fuera de turno…). Es el «no» del
 * servidor: llega al modelo como texto para que elija otra, y a la persona como un error de regla de negocio.
 */
public class IllegalMoveException extends DomainException {

    public IllegalMoveException(String message) {
        super(message);
    }
}
