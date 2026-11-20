package com.localagent.arena.dto;

import com.localagent.arena.model.Battle;
import com.localagent.arena.model.Fighter;
import com.localagent.arena.model.Item;
import com.localagent.arena.model.Side;

/**
 * El estado REAL de la batalla que vio un modelo al decidir: los mismos números que se le dieron en el prompt. Se enseña junto a lo que el
 * modelo dijo para poder comparar su razón con la realidad.
 *
 * @param hp        la vida de Gemma, y {@code maxHp} su máximo
 * @param energy    la energía de Gemma, y {@code maxEnergy} su máximo
 * @param rivalHp   la vida del rival, y {@code rivalMaxHp} su máximo (del rival no se le dice la energía)
 * @param botiquin  botiquines que le quedan en la mochila
 * @param batido    batidos que le quedan en la mochila
 */
public record ReactionState(int hp, int maxHp, int energy, int maxEnergy, int rivalHp, int rivalMaxHp, int botiquin, int batido) {

    public static ReactionState of(Battle battle) {
        Fighter me = battle.fighter(Side.GEMMA);
        Fighter rival = battle.fighter(Side.PLAYER);
        return new ReactionState(me.hp(), Fighter.MAX_HP, me.energy(), Fighter.MAX_ENERGY, rival.hp(), Fighter.MAX_HP,
                me.count(Item.BOTIQUIN), me.count(Item.BATIDO));
    }
}
