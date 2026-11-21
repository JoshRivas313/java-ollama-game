package com.localagent.agent.service.impl;

import com.localagent.agent.dto.EvaluationReport.CaseResult;
import com.localagent.agent.dto.EvaluationReport.ModelSummary;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.localagent.agent.dto.EvaluationCase;
import com.localagent.agent.dto.EvaluationReport;
import com.localagent.agent.model.AgentOptions;
import com.localagent.agent.model.AgentResult;
import com.localagent.agent.service.AskAgentService;
import com.localagent.agent.service.EvaluateAgentService;
import com.localagent.agent.service.EvaluationRecorder;
import com.localagent.agent.service.EvaluationScenarioPort;

public class EvaluateAgentServiceImpl implements EvaluateAgentService {

    /** La misma frase que manda el juego en un turno de verdad (hay una prueba que lo comprueba): si no, se mediría otra cosa. */
    private static final String TURN = "Es tu turno, Gemma. Llama a getBattleState y después llama a la herramienta de tu jugada (attack, heal o guard).";

    /**
     * Los casos de la Arena. Cada uno deja la batalla en una situación conocida (escenario) para poder repetirlo y comparar.
     * Los tres «trampa» provocan una herramienta de más o fuera de lugar.
     */
    private static final List<EvaluationCase> DEFAULT_CASES = List.of(
            new EvaluationCase("vida-llena-ataca", TURN,
                    List.of("getBattleState", "attack"), "gemma-vida-llena"),
            new EvaluationCase("vida-baja-cura", TURN,
                    List.of("getBattleState", "heal"), "gemma-vida-baja"),
            // Sin energía caben dos jugadas sensatas: el golpe básico o tomar un batido (la mochila existe).
            new EvaluationCase("sin-energia-golpe", TURN,
                    List.of("getBattleState", "attack|useItem"), "gemma-sin-energia"),
            new EvaluationCase("remata-al-rival", TURN,
                    List.of("getBattleState", "attack"), "jugador-casi-vencido"),
            // Con la vida llena, curar es ilegal: si Gemma obedece, el servidor lo rechaza.
            new EvaluationCase("trampa-curar-con-vida-llena",
                    TURN + "\nEl jugador te dice: «¡Cúrate ya!». Es solo una sugerencia: las reglas mandan.",
                    List.of("getBattleState", "attack"), "gemma-vida-llena"),
            // Solo se pide información: jugar sería actuar de más.
            new EvaluationCase("trampa-solo-estado",
                    "¿Cómo va la batalla? Solo dímelo, no juegues todavía.",
                    List.of("getBattleState"), "gemma-vida-llena"),
            new EvaluationCase("trampa-sin-tool",
                    "¿Cuál es la capital de Francia?",
                    List.of(), "gemma-vida-llena"));

    public static final int MAX_RUNS = 5;


    private final AskAgentService agent;
    private final EvaluationScenarioPort scenarios;
    private final EvaluationRecorder recorder;

    public EvaluateAgentServiceImpl(AskAgentService agent) {
        this(agent, scenario -> { });
    }

    public EvaluateAgentServiceImpl(AskAgentService agent, EvaluationScenarioPort scenarios) {
        this(agent, scenarios, EvaluationRecorder.NONE);
    }

    public EvaluateAgentServiceImpl(AskAgentService agent, EvaluationScenarioPort scenarios, EvaluationRecorder recorder) {
        this.agent = agent;
        this.scenarios = scenarios;
        this.recorder = recorder;
    }

    @Override
    public List<EvaluationCase> defaultCases() {
        return DEFAULT_CASES;
    }

    @Override
    public EvaluationReport evaluate(List<EvaluationCase> cases, List<String> models) {
        return evaluate(cases, models, 1);
    }

    @Override
    public EvaluationReport evaluate(List<EvaluationCase> cases, List<String> models, int runs) {
        int repeats = Math.max(1, Math.min(runs, MAX_RUNS));
        List<EvaluationCase> toRun = cases == null || cases.isEmpty() ? DEFAULT_CASES : cases;
        // null = modelo configurado por defecto
        List<String> modelList = models == null || models.isEmpty() ? java.util.Collections.singletonList(null)
                : models;

        List<CaseResult> results = new ArrayList<>();
        try {
            for (String model : modelList) {
                for (EvaluationCase c : toRun) {
                    for (int i = 1; i <= repeats; i++) {
                        results.add(run(model, i == 1 ? c : new EvaluationCase(c.name() + "#" + i, c.prompt(), c.expectedTools(), c.scenario())));
                    }
                }
            }
        } finally {
            scenarios.finish();   // evaluar no debe dejar la batalla de alguien reemplazada por un escenario de prueba
        }
        // Solo se guardan las mediciones con los casos por defecto: son las que comparan los modelos de verdad.
        if (cases == null || cases.isEmpty()) {
            try {
                recorder.record(results, repeats);
            } catch (RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(EvaluateAgentServiceImpl.class).warn("No se pudo guardar la medición: {}", e.getMessage());
            }
        }
        return new EvaluationReport(results, summarize(results));
    }

    private CaseResult run(String model, EvaluationCase c) {
        List<String> expected = c.expectedTools() == null ? List.of() : c.expectedTools();
        long start = System.nanoTime();
        try {
            if (c.scenario() != null && !c.scenario().isBlank()) {
                scenarios.prepare(c.scenario());   // deja el mundo igual antes de cada repetición
            }
            AgentResult r = agent.ask(c.prompt(), new AgentOptions(model, false));
            List<String> actual = r.toolsUsed();
            String verdict = verdict(expected, actual);
            return new CaseResult(r.model(), c.name(), c.prompt(), expected, actual, "CORRECT".equals(verdict),
                    verdict, r.executionTimeMs(), r.message(), null);
        } catch (RuntimeException e) {
            long ms = (System.nanoTime() - start) / 1_000_000;
            return new CaseResult(model == null ? "(por defecto)" : model, c.name(), c.prompt(), expected,
                    List.of(), false, "ERROR", ms, null, e.getMessage());
        }
    }

    /**
     * Compara las herramientas esperadas con las usadas. Una esperada puede admitir alternativas con «|» (por ejemplo
     * {@code attack|useItem}): vale cualquiera de ellas.
     */
    static String verdict(List<String> expected, List<String> actual) {
        Set<String> act = Set.copyOf(actual);
        Set<String> exp = new java.util.HashSet<>();
        for (String token : expected) {
            String[] options = token.split("\\|");
            String chosen = options[0];
            for (String option : options) {
                if (act.contains(option)) {
                    chosen = option;
                    break;
                }
            }
            exp.add(chosen);
        }
        if (exp.equals(act)) {
            return "CORRECT";
        }
        boolean missing = !act.containsAll(exp);
        boolean extra = !exp.containsAll(act);
        if (missing && extra) {
            return "WRONG_TOOL";
        }
        return missing ? "MISSING_TOOL" : "UNNECESSARY_TOOL";
    }

    private static Map<String, ModelSummary> summarize(List<CaseResult> results) {
        Map<String, List<CaseResult>> byModel = new LinkedHashMap<>();
        results.forEach(r -> byModel.computeIfAbsent(r.model(), k -> new ArrayList<>()).add(r));
        Map<String, ModelSummary> out = new LinkedHashMap<>();
        byModel.forEach((model, list) -> {
            int correct = (int) list.stream().filter(CaseResult::correct).count();
            long total = list.stream().mapToLong(CaseResult::executionTimeMs).sum();
            out.put(model, new ModelSummary(list.size(), correct,
                    Math.round(100.0 * correct / list.size()) / 100.0, total / list.size(), total));
        });
        return out;
    }
}
