package com.localagent.arena.service;

import com.localagent.arena.model.Battle;
import com.localagent.arena.model.BattleNotFoundException;
import com.localagent.arena.model.IllegalMoveException;
import com.localagent.arena.model.Move;
import com.localagent.arena.model.Side;
import com.localagent.arena.model.TurnEvent;

import java.time.Clock;

public class GemmaActionsUseCaseImpl implements GemmaActionsUseCase {

    private final BattleStorePort store;
    private final BattleResultPort results;
    private final Clock clock;

    public GemmaActionsUseCaseImpl(BattleStorePort store, BattleResultPort results, Clock clock) {
        this.store = store;
        this.results = results;
        this.clock = clock;
    }

    @Override
    public GemmaState state() {
        return GemmaState.of(battle());
    }

    @Override
    public ActionResult attack(String move) {
        Move parsed = Move.parse(move).orElseThrow(() -> new IllegalMoveException(
                "Ataque desconocido «%s». Los ataques son «golpe» y «rayo»".formatted(move)));
        if (parsed.kind() != Move.Kind.ATTACK) {
            throw new IllegalMoveException("«%s» no es un ataque: usa la herramienta %s".formatted(parsed.key(),
                    parsed.kind() == Move.Kind.HEAL ? "heal" : "guard"));
        }
        return play(parsed);
    }

    @Override
    public ActionResult heal() {
        return play(Move.CURAR);
    }

    @Override
    public ActionResult guard() {
        return play(Move.ESCUDO);
    }

    private ActionResult play(Move move) {
        Battle battle = battle();
        TurnEvent event = battle.play(Side.GEMMA, move);
        store.save(battle);
        BattleRecorder.recordIfOver(battle, results, clock);
        return new ActionResult(event.text(), battle.fighter(Side.GEMMA).hp(), battle.fighter(Side.PLAYER).hp(), battle.over());
    }

    private Battle battle() {
        return store.current().orElseThrow(BattleNotFoundException::new);
    }
}
