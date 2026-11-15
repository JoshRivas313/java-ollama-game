package com.localagent.arena.service;

import com.localagent.arena.model.Fighter;

public record FighterView(String name, int hp, int maxHp, int energy, int maxEnergy, boolean shieldUp, java.util.Map<String, Integer> bag) {

    static FighterView of(Fighter f) {
        java.util.Map<String, Integer> bag = new java.util.LinkedHashMap<>();
        for (com.localagent.arena.model.Item item : com.localagent.arena.model.Item.values()) {
            bag.put(item.key(), f.count(item));
        }
        return new FighterView(f.name(), f.hp(), Fighter.MAX_HP, f.energy(), Fighter.MAX_ENERGY, f.guarding(), bag);
    }
}
