package com.localagent.agent.service;

import com.localagent.agent.service.impl.EvaluateAgentServiceImpl;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import com.localagent.agent.dto.EvaluationCase;
import com.localagent.agent.dto.EvaluationReport;
import com.localagent.agent.dto.ModelStatus;
import com.localagent.agent.model.AgentIntent;
import com.localagent.agent.model.AgentOptions;
import com.localagent.agent.model.AgentResult;

class EvaluateAgentServiceTest {

    /** Agente falso que siempre usa las tools indicadas. */
    private static AskAgentService fake(List<String> tools) {
        return new AskAgentService() {
            public AgentResult ask(String message, AgentOptions options, com.localagent.agent.service.ProgressListener listener) {
                return new AgentResult("ok", AgentIntent.QUERY, options.model(), null, tools, 10, Map.of(), List.of());
            }
            public ModelStatus status() { return null; }
        };
    }

    private static String verdictFor(List<String> expected, List<String> actual) {
        EvaluationReport r = new EvaluateAgentServiceImpl(fake(actual))
                .evaluate(List.of(new EvaluationCase("c", "p", expected)), List.of("m"));
        return r.results().get(0).verdict();
    }

    @Test
    void classifiesToolMistakes() {
        assertEquals("CORRECT", verdictFor(List.of("a"), List.of("a")));
        assertEquals("UNNECESSARY_TOOL", verdictFor(List.of(), List.of("a")));
        assertEquals("UNNECESSARY_TOOL", verdictFor(List.of("a"), List.of("a", "heal")));
        assertEquals("MISSING_TOOL", verdictFor(List.of("a", "b"), List.of("a")));
        assertEquals("WRONG_TOOL", verdictFor(List.of("a"), List.of("b")));
    }

    @Test
    void summarizesAccuracyPerModel() {
        EvaluationReport r = new EvaluateAgentServiceImpl(fake(List.of("getBattleState", "attack")))
                .evaluate(null, List.of("m1"));
        // 7 casos por defecto; 4 esperan exactamente «mirar y atacar» (los otros piden curar, solo mirar o nada)
        assertEquals(7, r.byModel().get("m1").cases());
        assertEquals(4, r.byModel().get("m1").correct());
    }

    @Test
    void repiteCadaCasoParaMedirConQueFrecuenciaFalla() {
        EvaluationReport r = new EvaluateAgentServiceImpl(fake(List.of("getBattleState")))
                .evaluate(List.of(new EvaluationCase("trampa-solo-estado", "p", List.of("getBattleState"))), List.of("m"), 3);

        assertEquals(List.of("trampa-solo-estado", "trampa-solo-estado#2", "trampa-solo-estado#3"),
                r.results().stream().map(EvaluationReport.CaseResult::caseName).toList());
        assertEquals(3, r.byModel().get("m").cases());
    }

    @Test
    void lasRepeticionesSeAcotanEntre1Y5() {
        EvaluateAgentServiceImpl uc = new EvaluateAgentServiceImpl(fake(List.of()));
        List<EvaluationCase> one = List.of(new EvaluationCase("c", "p", List.of()));
        assertEquals(1, uc.evaluate(one, List.of("m"), 0).results().size());
        assertEquals(5, uc.evaluate(one, List.of("m"), 99).results().size());
    }

    @Test
    void cadaRepeticionDejaElMundoEnElEscenarioDelCasoAntesDePreguntar() {
        java.util.List<String> prepared = new java.util.ArrayList<>();
        EvaluateAgentServiceImpl uc = new EvaluateAgentServiceImpl(fake(List.of("getBattleState")), prepared::add);

        uc.evaluate(List.of(new EvaluationCase("c", "p", List.of("getBattleState"), "gemma-vida-llena")), List.of("m"), 3);

        assertEquals(List.of("gemma-vida-llena", "gemma-vida-llena", "gemma-vida-llena"), prepared);
    }

    @Test
    void unEscenarioDesconocidoEsUnErrorDelCasoYNoRompeElInforme() {
        EvaluateAgentServiceImpl uc = new EvaluateAgentServiceImpl(fake(List.of()), scenario -> {
            throw new IllegalArgumentException("Escenario desconocido: " + scenario);
        });

        EvaluationReport r = uc.evaluate(List.of(new EvaluationCase("c", "p", List.of(), "nada")), List.of("m"));

        assertEquals("ERROR", r.results().get(0).verdict());
    }

    @Test
    void losCasosPorDefectoUsanSoloEscenariosQueExisten() {
        for (EvaluationCase c : new EvaluateAgentServiceImpl(fake(List.of())).defaultCases()) {
            org.junit.jupiter.api.Assertions.assertTrue(c.scenario() == null
                    || com.localagent.arena.service.impl.EvaluationScenarioPortImpl.NAMES.contains(c.scenario()), c.name());
        }
    }

    @Test
    void alTerminarLaEvaluacionSeAvisaParaRestaurarElMundo() {
        int[] finished = {0};
        EvaluationScenarioPort port = new EvaluationScenarioPort() {
            public void prepare(String scenario) { }
            public void finish() { finished[0]++; }
        };
        new EvaluateAgentServiceImpl(fake(List.of()), port).evaluate(
                List.of(new EvaluationCase("c", "p", List.of(), "x"), new EvaluationCase("d", "p", List.of(), "x")), List.of("m", "n"), 2);
        assertEquals(1, finished[0], "una sola vez, al final de todo");
    }

    @Test
    void unaHerramientaEsperadaPuedeAdmitirAlternativas() {
        List<String> expected = List.of("getBattleState", "attack|useItem");
        assertEquals("CORRECT", verdictFor(expected, List.of("getBattleState", "attack")));
        assertEquals("CORRECT", verdictFor(expected, List.of("getBattleState", "useItem")));
        assertEquals("WRONG_TOOL", verdictFor(expected, List.of("getBattleState", "heal")));
        assertEquals("MISSING_TOOL", verdictFor(expected, List.of("getBattleState")));
    }

    @Test
    void soloSeGuardanLasMedicionesConLosCasosPorDefecto() {
        List<Integer> recorded = new java.util.ArrayList<>();
        EvaluateAgentServiceImpl uc = new EvaluateAgentServiceImpl(fake(List.of("getBattleState")), scenario -> { },
                (results, runs) -> recorded.add(runs));

        uc.evaluate(List.of(new EvaluationCase("mio", "p", List.of("getBattleState"))), List.of("m"), 2);
        assertEquals(List.of(), recorded, "un caso propio no es una medición de referencia");

        uc.evaluate(null, List.of("m"), 2);
        assertEquals(List.of(2), recorded);
    }

    @Test
    void siGuardarLaMedicionFallaLaEvaluacionSigueFuncionando() {
        EvaluateAgentServiceImpl uc = new EvaluateAgentServiceImpl(fake(List.of("getBattleState")), scenario -> { },
                (results, runs) -> { throw new IllegalStateException("base caída"); });
        assertEquals(14, uc.evaluate(null, List.of("m"), 2).results().size());
    }
}
