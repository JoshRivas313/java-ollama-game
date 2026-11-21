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

    // ---- «Medir ahora»: la evaluación cuenta su avance repetición a repetición ----

    private static final class Recording implements EvaluationListener {
        final List<String> events = new java.util.ArrayList<>();
        List<String> models, cases;
        int runs, total;
        boolean saved;
        public void started(List<String> m, List<String> c, int r, int t) { models = m; cases = c; runs = r; total = t; events.add("start"); }
        public void result(EvaluationReport.CaseResult r, int done, int t) { events.add("run:" + done + "/" + t + ":" + r.caseName()); }
        public void finished(boolean s, Map<String, EvaluationReport.ModelSummary> summary) { saved = s; events.add("fin"); }
    }

    @Test
    void enDirectoCadaRepeticionLlegaEnCuantoTerminaYAlFinalSeDiceSiQuedoGuardada() {
        List<Integer> recorded = new java.util.ArrayList<>();
        EvaluateAgentServiceImpl uc = new EvaluateAgentServiceImpl(fake(List.of("getBattleState")), scenario -> { },
                (results, runs) -> recorded.add(runs));
        Recording rec = new Recording();

        EvaluationReport report = uc.evaluate(null, List.of("a", "b"), 2, rec);

        assertEquals(2 * 7 * 2, rec.total, "modelos x escenarios x repeticiones");
        assertEquals(List.of("a", "b"), rec.models);
        assertEquals(7, rec.cases.size());
        assertEquals(2, rec.runs);
        assertEquals("start", rec.events.get(0));
        assertEquals("fin", rec.events.get(rec.events.size() - 1), "lo último es el final");
        assertEquals(rec.total, rec.events.stream().filter(e -> e.startsWith("run:")).count());
        assertEquals("run:1/28:vida-llena-ataca", rec.events.get(1));
        assertEquals("run:2/28:vida-llena-ataca#2", rec.events.get(2), "las repeticiones se nombran caso#2");
        assertEquals(28, report.results().size());
        assertEquals(true, rec.saved);
        assertEquals(List.of(2), recorded);
    }

    @Test
    void enDirectoSoloPuedeHaberUnaEvaluacionALaVez() throws Exception {
        java.util.concurrent.CountDownLatch inside = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
        AskAgentService slow = new AskAgentService() {
            public AgentResult ask(String message, AgentOptions options, com.localagent.agent.service.ProgressListener listener) {
                inside.countDown();
                try { release.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                return new AgentResult("ok", AgentIntent.QUERY, options.model(), null, List.of(), 10, Map.of(), List.of());
            }
            public ModelStatus status() { return null; }
        };
        EvaluateAgentServiceImpl uc = new EvaluateAgentServiceImpl(slow);
        Thread first = Thread.ofVirtual().start(() -> uc.evaluate(null, List.of("m"), 1, EvaluationListener.NONE));
        inside.await();

        org.junit.jupiter.api.Assertions.assertThrows(com.localagent.common.model.ModelBusyException.class,
                () -> uc.evaluate(null, List.of("m"), 1, EvaluationListener.NONE), "la segunda se rechaza mientras corre la primera");
        release.countDown();
        first.join();
        assertEquals(7, uc.evaluate(null, List.of("m"), 1, EvaluationListener.NONE).results().size(), "al terminar, se puede volver a medir");
    }

    @Test
    void siElClienteSeVaSeDetieneYNoGuardaUnaMedicionAMedias() {
        List<Integer> recorded = new java.util.ArrayList<>();
        List<String> prepared = new java.util.ArrayList<>();
        int[] asked = {0};
        AskAgentService interrupting = new AskAgentService() {
            public AgentResult ask(String message, AgentOptions options, com.localagent.agent.service.ProgressListener listener) {
                if (++asked[0] == 3) {
                    Thread.currentThread().interrupt();   // el cliente cerró la pestaña a mitad de la medición
                }
                return new AgentResult("ok", AgentIntent.QUERY, options.model(), null, List.of("getBattleState"), 10, Map.of(), List.of());
            }
            public ModelStatus status() { return null; }
        };
        Recording rec = new Recording();
        EvaluateAgentServiceImpl uc = new EvaluateAgentServiceImpl(interrupting, prepared::add, (results, runs) -> recorded.add(runs));

        EvaluationReport report = uc.evaluate(null, List.of("m"), 1, rec);

        assertEquals(3, report.results().size(), "se detuvo al tercer caso, no siguió con los 7");
        assertEquals(3, asked[0]);
        assertEquals(List.of(), recorded, "una medición a medias no se guarda");
        assertEquals(false, rec.events.contains("fin"), "tampoco se anuncia como terminada");
        assertEquals(true, Thread.interrupted(), "(se limpia la marca de interrupción para no contagiar a otras pruebas)");
    }

    @Test
    void siQuienMiraFallaLaMedicionSigueYSeGuarda() {
        List<Integer> recorded = new java.util.ArrayList<>();
        EvaluateAgentServiceImpl uc = new EvaluateAgentServiceImpl(fake(List.of("getBattleState")), scenario -> { },
                (results, runs) -> recorded.add(runs));
        EvaluationListener broken = new EvaluationListener() {
            public void result(EvaluationReport.CaseResult r, int done, int t) { throw new IllegalStateException("pantalla rota"); }
        };
        assertEquals(14, uc.evaluate(null, List.of("m"), 2, broken).results().size());
        assertEquals(List.of(2), recorded, "aunque el que mira falle, la medición se guarda");
    }

    @Test
    void enDirectoUnaMedicionDondeTodoFalloNoSeGuarda() {
        AskAgentService down = new AskAgentService() {
            public AgentResult ask(String message, AgentOptions options, com.localagent.agent.service.ProgressListener listener) {
                throw new IllegalStateException("No se pudo conectar con Ollama");
            }
            public ModelStatus status() { return null; }
        };
        List<Integer> recorded = new java.util.ArrayList<>();
        Recording rec = new Recording();
        EvaluateAgentServiceImpl uc = new EvaluateAgentServiceImpl(down, scenario -> { }, (results, runs) -> recorded.add(runs));

        EvaluationReport report = uc.evaluate(null, List.of("m"), 1, rec);

        assertEquals(7, report.results().size());
        assertEquals(true, report.results().stream().allMatch(r -> "ERROR".equals(r.verdict())));
        assertEquals(List.of(), recorded, "siete errores no son una medición");
        assertEquals(false, rec.saved, "y se le dice a quien mira que no quedó guardada");
        assertEquals("fin", rec.events.get(rec.events.size() - 1));
    }

    @Test
    void laMedicionRapidaSonTresCasosPorDefectoSeMideEnMenosTiempoYTambienSeGuarda() {
        List<Integer> recorded = new java.util.ArrayList<>();
        List<EvaluationCase> results = new java.util.ArrayList<>();
        EvaluateAgentServiceImpl uc = new EvaluateAgentServiceImpl(fake(List.of("getBattleState", "attack")), scenario -> { },
                (r, runs) -> recorded.add(r.size()));

        List<EvaluationCase> quick = uc.quickCases();
        assertEquals(List.of("vida-llena-ataca", "vida-baja-cura", "trampa-curar-con-vida-llena"), quick.stream().map(EvaluationCase::name).toList(),
                "el fácil, el de criterio y la trampa, en el orden en que se cuentan");
        assertEquals(true, uc.defaultCases().containsAll(quick), "son casos por defecto, no inventados");

        Recording rec = new Recording();
        EvaluationReport report = uc.evaluate(quick, List.of("a", "b"), 1, rec);

        assertEquals(6, report.results().size(), "2 modelos x 3 situaciones x 1 repetición");
        assertEquals(6, rec.total);
        assertEquals(List.of(6), recorded, "una medición rápida también queda guardada");
        assertEquals(true, rec.saved);
        assertEquals(3, rec.cases.size());
    }

    @Test
    void unCasoPropioSigueSinGuardarseAunqueSeMidaEnDirecto() {
        List<Integer> recorded = new java.util.ArrayList<>();
        EvaluateAgentServiceImpl uc = new EvaluateAgentServiceImpl(fake(List.of("getBattleState")), scenario -> { }, (r, runs) -> recorded.add(runs));
        Recording rec = new Recording();
        uc.evaluate(List.of(new EvaluationCase("mio", "p", List.of("getBattleState"))), List.of("m"), 1, rec);
        assertEquals(List.of(), recorded, "no es una medición de referencia");
        assertEquals(false, rec.saved);
    }

    @Test
    void cadaCasoPorDefectoTieneSuDescripcionEnLaPantallaDeMedirAhora() throws Exception {
        // Mientras se espera, la pantalla cuenta en palabras qué situación se está probando: si se añade un caso sin describirlo, se vería su nombre técnico.
        String js = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/static/app.js"));
        for (EvaluationCase c : new EvaluateAgentServiceImpl(fake(List.of())).defaultCases()) {
            org.junit.jupiter.api.Assertions.assertTrue(js.contains("\"" + c.name() + "\": { title: \""),
                    "falta describir «" + c.name() + "» en EVAL_CASES de app.js");
        }
        org.junit.jupiter.api.Assertions.assertEquals(7, new EvaluateAgentServiceImpl(fake(List.of())).defaultCases().size());
    }
}
