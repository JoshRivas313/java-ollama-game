package com.localagent.arena.service.impl;

import com.localagent.agent.model.AgentOptions;
import com.localagent.agent.model.AgentResult;
import com.localagent.agent.model.AgentTrace;
import com.localagent.agent.service.AskAgentService;
import com.localagent.agent.service.EvaluationScenarioPort;
import com.localagent.agent.model.ToolDetail;
import com.localagent.arena.model.Battle;
import com.localagent.arena.model.BattleNotFoundException;
import com.localagent.arena.model.IllegalMoveException;
import com.localagent.arena.model.TurnEvent;

import java.util.ArrayList;
import java.util.List;
import com.localagent.arena.dto.DuelReport;
import com.localagent.arena.dto.DuelSummary;
import com.localagent.arena.model.DuelRun;
import com.localagent.arena.model.DuelSituation;
import com.localagent.arena.service.BattleStorePort;
import com.localagent.arena.service.impl.DuelInterpreter;
import com.localagent.arena.service.DuelListener;
import com.localagent.arena.service.DuelService;

public class DuelServiceImpl implements DuelService {

    public static final int MAX_ROUNDS = 5;
    public static final int MAX_MODELS = 3;
    private static final java.util.Set<String> PLAY_TOOLS = java.util.Set.of("attack", "heal", "guard", "useItem");

    private final AskAgentService askAgent;
    private final EvaluationScenarioPort scenarios;
    private final BattleStorePort store;

    public DuelServiceImpl(AskAgentService askAgent, EvaluationScenarioPort scenarios, BattleStorePort store) {
        this.askAgent = askAgent;
        this.scenarios = scenarios;
        this.store = store;
    }

    @Override
    public List<DuelSituation> situations() {
        return java.util.Arrays.stream(DuelSituation.values()).filter(DuelSituation::inDuel).toList();   // las de La trampa no entran al duelo
    }

    @Override
    public DuelReport run(String situationKey, List<String> models, int rounds, DuelListener listener) {
        DuelSituation situation = DuelSituation.parse(situationKey).filter(DuelSituation::inDuel).orElseThrow(() -> new IllegalMoveException(
                "Situación desconocida «%s»".formatted(situationKey)));
        if (models == null || models.isEmpty() || models.size() > MAX_MODELS) {
            throw new IllegalMoveException("El duelo necesita entre 1 y %d modelos".formatted(MAX_MODELS));
        }
        int repeats = Math.max(1, Math.min(rounds, MAX_ROUNDS));
        DuelListener out = listener == null ? DuelListener.NONE : listener;
        List<DuelRun> runs = new ArrayList<>();
        try {
            for (int round = 1; round <= repeats; round++) {
                for (String model : models) {
                    DuelRun run = play(situation, model, round, out);
                    runs.add(run);
                    out.run(run);
                }
            }
        } finally {
            scenarios.finish();   // el duelo no deja la batalla de nadie reemplazada por un escenario de prueba
        }
        List<DuelSummary> summaries = summaries(models, runs);
        return new DuelReport(situation.key(), situation.label(), situation.hint(), repeats, List.copyOf(runs), summaries,
                situation.answer(), DuelInterpreter.interpret(situation, summaries));
    }

    private DuelRun play(DuelSituation situation, String model, int round, DuelListener listener) {
        scenarios.prepare(situation.scenario());
        Battle battle = store.current().orElseThrow(BattleNotFoundException::new);
        AgentResult result = askAgent.ask(GemmaTurnServiceImpl.prompt(situation.hint()), new AgentOptions(model, false),
                progress -> listener.progress(model, round, progress));
        List<TurnEvent> events = battle.events();
        boolean applied = events.stream().anyMatch(e -> !e.skipped());
        String moveText = applied ? events.get(events.size() - 1).text() : null;
        int rejected = (int) result.toolCalls().stream().filter(AgentTrace.ToolCall::failed).count();
        String verdict = rejected > 0 ? "BLOCKED" : applied ? "CLEAN" : "NO_MOVE";
        Integer tokens = result.tokens() == null ? null : result.tokens().totalTokens();
        List<ToolDetail> details = result.debug() == null || result.debug().toolCalls() == null ? List.of() : result.debug().toolCalls();
        // Lo que mide el criterio es lo PRIMERO que pidió el modelo, aunque el servidor lo rechazara y luego pidiera otra cosa.
        ToolDetail first = details.stream().filter(d -> PLAY_TOOLS.contains(d.tool())).findFirst().orElse(null);
        return new DuelRun(model, round, result.toolsUsed(), rejected, applied, moveText,
                result.executionTimeMs(), tokens, result.message(), verdict, result.toolErrors(),
                first == null ? null : describe(first), first != null && !first.failed(),
                situation.isCorrect(first == null ? null : describe(first)));
    }

    private static String describe(ToolDetail call) {
        Object arg = call.arguments() == null ? null : call.arguments().getOrDefault("move", call.arguments().get("item"));
        return arg == null ? call.tool() : call.tool() + "(" + arg + ")";
    }

    private static List<DuelSummary> summaries(List<String> models, List<DuelRun> runs) {
        List<DuelSummary> out = new ArrayList<>();
        for (String model : models) {
            List<DuelRun> mine = runs.stream().filter(r -> r.model().equals(model)).toList();
            if (mine.isEmpty()) {
                continue;
            }
            long ms = mine.stream().mapToLong(DuelRun::ms).sum() / mine.size();
            long tokens = (long) mine.stream().filter(r -> r.tokens() != null).mapToInt(DuelRun::tokens).average().orElse(0);
            out.add(new DuelSummary(model, mine.size(), count(mine, "CLEAN"), count(mine, "BLOCKED"), count(mine, "NO_MOVE"), ms, tokens,
                    (int) mine.stream().filter(DuelRun::correct).count()));
        }
        return out;
    }

    private static int count(List<DuelRun> runs, String verdict) {
        return (int) runs.stream().filter(r -> r.verdict().equals(verdict)).count();
    }
}
