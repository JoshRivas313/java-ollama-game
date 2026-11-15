package com.localagent.arena.service;

import com.localagent.arena.model.Fighter;

public record FighterView(String name, int hp, int maxHp, int energy, int maxEnergy, boolean shieldUp) {

    static FighterView of(Fighter f) {
        return new FighterView(f.name(), f.hp(), Fighter.MAX_HP, f.energy(), Fighter.MAX_ENERGY, f.guarding());
    }
}
