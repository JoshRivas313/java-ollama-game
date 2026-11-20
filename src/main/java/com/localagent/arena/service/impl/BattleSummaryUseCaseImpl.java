package com.localagent.arena.service.impl;

import com.localagent.agent.model.AgentOptions;
import com.localagent.arena.model.Battle;
import com.localagent.arena.model.BattleNotFoundException;
import com.localagent.arena.model.IllegalMoveException;
import com.localagent.arena.model.Side;
import com.localagent.arena.model.TurnEvent;
import com.localagent.common.service.ModelGate;
import com.localagent.common.service.ModelPolicy;

import java.text.Normalizer;
import java.util.Locale;
import java.util.stream.Collectors;
import com.localagent.arena.dto.BattleSummary;
import com.localagent.arena.model.NarrationDraft;
import com.localagent.arena.service.BattleNarratorPort;
import com.localagent.arena.service.BattleStorePort;
import com.localagent.arena.service.BattleSummaryUseCase;

public class BattleSummaryUseCaseImpl implements BattleSummaryUseCase {

    private final BattleNarratorPort narrator;
    private final BattleStorePort store;
    private final ModelPolicy modelPolicy;
    private final ModelGate gate;

    public BattleSummaryUseCaseImpl(BattleNarratorPort narrator, BattleStorePort store, ModelPolicy modelPolicy, ModelGate gate) {
        this.narrator = narrator;
        this.store = store;
        this.modelPolicy = modelPolicy;
        this.gate = gate;
    }

    @Override
    public BattleSummary summarize(AgentOptions options) {
        Battle battle = store.current().orElseThrow(BattleNotFoundException::new);
        if (!battle.over()) {
            throw new IllegalMoveException("La batalla sigue en curso: el resumen se hace cuando termina");
        }
        AgentOptions opts = options == null ? AgentOptions.defaults() : options;
        modelPolicy.ensureAllowed(opts.model());
        long start = System.nanoTime();
        NarrationDraft draft = gate.run(() -> narrator.narrate(transcript(battle), opts));
        long ms = (System.nanoTime() - start) / 1_000_000;

        Side winner = battle.winner();
        // El ganador lo decide el servidor: el modelo puede equivocarse (o inventar) y aquí se ve.
        boolean verified = plain(draft.winner()).equals(plain(winner.label()))
                || (winner == Side.PLAYER && plain(draft.winner()).equals("tu"));
        return new BattleSummary(winner.label(), battle.round(), draft.bestMove(), draft.keyMoment(), draft.advice(),
                draft.winner(), verified, draft.model(), ms, draft.usage());
    }

    static String transcript(Battle battle) {
        return battle.events().stream()
                .map(e -> "Ronda %d · %s".formatted(e.round(), e.text()))
                .collect(Collectors.joining("\n"));
    }

    private static String plain(String s) {
        return s == null ? "" : Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).strip();
    }
}
