package com.localagent.arena.service.impl;

import com.localagent.arena.model.Battle;
import com.localagent.arena.model.BattleNotFoundException;
import com.localagent.arena.model.IllegalMoveException;
import com.localagent.arena.model.Move;
import com.localagent.arena.model.Side;
import com.localagent.arena.model.TurnEvent;

import java.time.Clock;
import com.localagent.arena.dto.ActionResult;
import com.localagent.arena.dto.GemmaState;
import com.localagent.arena.service.impl.BattleRecorder;
import com.localagent.arena.service.BattleResultPort;
import com.localagent.arena.service.BattleStorePort;
import com.localagent.arena.service.GemmaActionsService;

public class GemmaActionsServiceImpl implements GemmaActionsService {

    private final BattleStorePort store;
    private final BattleResultPort results;
    private final Clock clock;

    public GemmaActionsServiceImpl(BattleStorePort store, BattleResultPort results, Clock clock) {
        this.store = store;
        this.results = results;
        this.clock = clock;
    }

    @Override
    public GemmaState state() {
        return GemmaState.of(battle(), results.scoreboard());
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

    @Override
    public ActionResult useItem(String item) {
        com.localagent.arena.model.Item parsed = com.localagent.arena.model.Item.parse(item).orElseThrow(() -> new IllegalMoveException(
                "Objeto desconocido «%s». Los objetos son «botiquin» y «batido»".formatted(item)));
        Battle battle = battle();
        TurnEvent event = battle.useItem(Side.GEMMA, parsed);
        store.save(battle);
        return new ActionResult(event.text(), battle.fighter(Side.GEMMA).hp(), battle.fighter(Side.PLAYER).hp(), battle.over());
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
