package com.localagent.arena.model;

import com.localagent.common.model.DomainException;

public class BattleNotFoundException extends DomainException {

    public BattleNotFoundException() {
        super("No hay ninguna batalla en curso. Empieza una nueva.");
    }
}
