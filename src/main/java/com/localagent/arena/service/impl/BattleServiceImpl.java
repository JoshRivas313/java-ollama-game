package com.localagent.arena.service.impl;

import com.localagent.arena.model.Battle;
import com.localagent.arena.model.BattleNotFoundException;
import com.localagent.arena.model.IllegalMoveException;
import com.localagent.arena.model.Move;
import com.localagent.arena.model.Side;

import java.time.Clock;
import com.localagent.arena.dto.BattleView;
import com.localagent.arena.dto.Scoreboard;
import com.localagent.arena.service.impl.BattleRecorder;
import com.localagent.arena.service.BattleResultPort;
import com.localagent.arena.service.BattleStorePort;
import com.localagent.arena.service.BattleService;

public class BattleServiceImpl implements BattleService {

    private final BattleStorePort store;
    private final BattleResultPort results;
    private final Clock clock;

    public BattleServiceImpl(BattleStorePort store, BattleResultPort results, Clock clock) {
        this.store = store;
        this.results = results;
        this.clock = clock;
    }

    @Override
    public BattleView start() {
        Battle battle = Battle.startWithWeather(store.nextId());
        store.save(battle);
        return BattleView.of(battle);
    }

    @Override
    public BattleView current() {
        return BattleView.of(store.current().orElseThrow(BattleNotFoundException::new));
    }

    @Override
    public BattleView playerMove(String move) {
        Battle battle = store.current().orElseThrow(BattleNotFoundException::new);
        Move parsed = Move.parse(move).orElseThrow(() -> new IllegalMoveException(
                "Jugada desconocida «%s». Las jugadas son: golpe, rayo, escudo y curar".formatted(move)));
        battle.play(Side.PLAYER, parsed);
        store.save(battle);
        BattleRecorder.recordIfOver(battle, results, clock);
        return BattleView.of(battle);
    }

    @Override
    public BattleView playerItem(String item) {
        Battle battle = store.current().orElseThrow(BattleNotFoundException::new);
        com.localagent.arena.model.Item parsed = com.localagent.arena.model.Item.parse(item).orElseThrow(() -> new IllegalMoveException(
                "Objeto desconocido «%s». Los objetos son: botiquin y batido".formatted(item)));
        battle.useItem(Side.PLAYER, parsed);
        store.save(battle);
        return BattleView.of(battle);
    }

    @Override
    public Scoreboard scoreboard() {
        return results.scoreboard();
    }
}
