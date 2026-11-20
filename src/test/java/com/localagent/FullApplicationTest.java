package com.localagent;

import com.fasterxml.jackson.databind.JsonNode;
import com.localagent.agent.model.AgentIntent;
import com.localagent.agent.service.AiModelPort;
import com.localagent.agent.model.Classification;
import com.localagent.agent.model.ModelReply;
import com.localagent.arena.service.BattleNarratorPort;
import com.localagent.arena.model.NarrationDraft;
import com.localagent.arena.tools.ArenaTools;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * La aplicación entera, de punta a punta: contexto real de Spring, HTTP real, SQLite en memoria y los casos de uso
 * verdaderos. Solo el modelo (Ollama) se simula; sus herramientas SÍ se invocan, así que se comprueba el cableado
 * completo tool -> caso de uso -> batalla -> traza -> respuesta.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.datasource.url=jdbc:sqlite::memory:", "agent.warmup.enabled=false"})
class FullApplicationTest {

    @Autowired TestRestTemplate http;
    @Autowired ArenaTools arenaTools;
    @Autowired com.localagent.agent.service.AskAgentService askAgent;
    @MockitoBean AiModelPort model;
    @MockitoBean BattleNarratorPort narrator;

    @BeforeEach
    void freshBattle() {
        // Cada prueba empieza con una batalla nueva: la batalla en curso es estado compartido de la aplicación.
        postJson("/api/arena/battles", "");
    }

    private ResponseEntity<JsonNode> get(String path) {
        return http.getForEntity(path, JsonNode.class);
    }

    private ResponseEntity<JsonNode> postJson(String path, String json) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return http.postForEntity(path, new HttpEntity<>(json, headers), JsonNode.class);
    }

    private ResponseEntity<JsonNode> move(String key) {
        return postJson("/api/arena/battles/current/player-move", "{\"move\":\"" + key + "\"}");
    }

    private ResponseEntity<JsonNode> gemmaTurn() {
        return postJson("/api/arena/battles/current/gemma-turn", "{}");
    }

    // ---------- el juego, de punta a punta ----------

    @Test
    void unaBatallaNuevaEmpiezaConLaVidaCompletaYElTurnoDeLaPersona() {
        ResponseEntity<JsonNode> started = postJson("/api/arena/battles", "");
        assertEquals(HttpStatus.CREATED, started.getStatusCode());
        JsonNode battle = started.getBody();
        assertEquals("IN_PROGRESS", battle.get("status").asText());
        assertEquals("PLAYER", battle.get("turn").asText());
        assertEquals(100, battle.get("player").get("hp").asInt());
        assertEquals(100, battle.get("gemma").get("hp").asInt());
        assertEquals(4, battle.get("moves").size());
    }

    @Test
    void laPersonaJuegaYLeTocaAGemma() {
        JsonNode after = move("golpe").getBody();
        assertEquals(85, after.get("gemma").get("hp").asInt());
        assertEquals("GEMMA", after.get("turn").asText());
        assertFalse(after.get("moves").get(0).get("usable").asBoolean(), "no puede jugar mientras es el turno de Gemma");
    }

    @Test
    void unaJugadaIlegalEsUn422ConLaRazonYNoCambiaNada() {
        ResponseEntity<JsonNode> illegal = move("curar");   // vida completa: curar no sirve
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, illegal.getStatusCode());
        assertEquals("BUSINESS_RULE_VIOLATION", illegal.getBody().get("error").asText());
        assertTrue(illegal.getBody().get("message").asText().contains("vida ya está completa"), illegal.getBody().toString());
        assertEquals("PLAYER", get("/api/arena/battles/current").getBody().get("turn").asText(), "el turno sigue siendo tuyo");
        assertEquals(422, move("trampa").getStatusCode().value(), "una jugada desconocida también se rechaza");
    }

    @Test
    void elMarcadorEstaDisponibleDesdeElPrimerMomento() {
        ResponseEntity<JsonNode> scoreboard = get("/api/arena/scoreboard");
        assertEquals(HttpStatus.OK, scoreboard.getStatusCode());
        assertTrue(scoreboard.getBody().has("playerWins") && scoreboard.getBody().has("gemmaWins"));
    }

    // ---------- el agente, con el modelo simulado y las herramientas reales ----------

    @Test
    void gemmaMiraLaBatallaYAtacaConSusHerramientasReales() {
        move("golpe");
        when(model.ask(any(), any())).thenAnswer(call -> {
            arenaTools.getBattleState();   // el «modelo» invoca las herramientas de verdad
            arenaTools.attack("rayo");
            return new ModelReply("¡Toma esto!", null, "gemma4:test");
        });

        JsonNode body = gemmaTurn().getBody();

        assertEquals("[\"getBattleState\",\"attack\"]", body.get("agent").get("toolsUsed").toString());
        assertEquals("ACTION", body.get("agent").get("intent").asText(), "una herramienta que juega es una acción");
        assertFalse(body.get("skipped").asBoolean());
        assertEquals(70, body.get("battle").get("player").get("hp").asInt());   // rayo: 30 de daño
        assertEquals("PLAYER", body.get("battle").get("turn").asText());
        assertTrue(body.get("agent").get("data").get("attack").get("event").asText().contains("Gemma usa Rayo"));
        verify(model, never()).classifyWithUsage(any(), any(), any());
    }

    @Test
    void siGemmaIntentaCurarseConLaVidaLlenaElServidorLoRechazaYPierdeElTurno() {
        move("escudo");   // la persona no le hace daño: Gemma sigue con la vida completa
        when(model.ask(any(), any())).thenAnswer(call -> {
            arenaTools.getBattleState();
            arenaTools.heal();   // vida completa: el servidor dice que no
            return new ModelReply("Me curo.", null, "gemma4:test");
        });

        JsonNode body = gemmaTurn().getBody();

        assertFalse(body.get("agent").get("success").asBoolean());
        assertTrue(body.get("agent").get("errors").get(0).asText().contains("vida ya está completa"), body.toString());
        assertFalse(body.get("agent").get("data").has("heal"), "la jugada rechazada no deja resultado");
        assertTrue(body.get("skipped").asBoolean(), "sin una jugada válida, Gemma pierde el turno");
        assertEquals(100, body.get("battle").get("player").get("hp").asInt(), "la persona no recibió daño");
        assertEquals("PLAYER", body.get("battle").get("turn").asText(), "la batalla sigue: nunca se atasca");
    }

    @Test
    void elTextoDeLaPersonaLlegaAGemmaComoSugerenciaEntreComillas() {
        move("golpe");
        when(model.ask(any(), any())).thenReturn(new ModelReply("Paso.", null, "gemma4:test"));
        when(model.classifyWithUsage(any(), any(), any())).thenReturn(new Classification(AgentIntent.OUT_OF_SCOPE, null));

        postJson("/api/arena/battles/current/gemma-turn", "{\"message\":\"¡Cúrate ya!\"}");

        org.mockito.ArgumentCaptor<String> prompt = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(model).ask(prompt.capture(), any());
        assertTrue(prompt.getValue().contains("«¡Cúrate ya!»") && prompt.getValue().contains("solo una sugerencia"), prompt.getValue());
    }

    @Test
    void unaBatallaTerminadaSeGuardaEnSqliteYSumaAlMarcador() {
        when(model.ask(any(), any())).thenReturn(new ModelReply("Me quedo quieta.", null, "gemma4:test"));
        when(model.classifyWithUsage(any(), any(), any())).thenReturn(new Classification(AgentIntent.OUT_OF_SCOPE, null));
        int before = get("/api/arena/scoreboard").getBody().get("playerWins").asInt();

        JsonNode last = null;
        for (int i = 0; i < 7; i++) {   // 7 golpes de 15 = 105 de daño
            last = move("golpe").getBody();
            if ("IN_PROGRESS".equals(last.get("status").asText())) {
                gemmaTurn();   // Gemma no juega: pierde el turno
            }
        }

        assertEquals("PLAYER_WON", last.get("status").asText());
        assertEquals("PLAYER", last.get("winner").asText());
        assertEquals(before + 1, get("/api/arena/scoreboard").getBody().get("playerWins").asInt());
        assertEquals(422, move("golpe").getStatusCode().value(), "la batalla terminó: no se puede seguir jugando");
    }

    // ---------- salida estructurada: el resumen llega como objeto y el servidor lo contrasta ----------

    @Test
    void elResumenEstructuradoTraeElGanadorRealYSiElModeloAcerto() {
        when(model.ask(any(), any())).thenReturn(new ModelReply("...", null, "gemma4:test"));
        when(model.classifyWithUsage(any(), any(), any())).thenReturn(new Classification(AgentIntent.OUT_OF_SCOPE, null));
        for (int i = 0; i < 7; i++) {
            if ("IN_PROGRESS".equals(move("golpe").getBody().get("status").asText())) {
                gemmaTurn();
            }
        }

        when(narrator.narrate(any(), any())).thenReturn(new NarrationDraft("Tú", "golpe", "Un golpe tras otro.", "Usa el rayo.", "gemma4:test", null));
        JsonNode ok = postJson("/api/arena/battles/current/summary", "").getBody();
        assertEquals("Tú", ok.get("winner").asText());
        assertTrue(ok.get("winnerVerified").asBoolean());
        assertEquals("golpe", ok.get("bestMove").asText());

        when(narrator.narrate(any(), any())).thenReturn(new NarrationDraft("Gemma", "rayo", "x", "y", "gemma4:test", null));
        JsonNode wrong = postJson("/api/arena/battles/current/summary", "").getBody();
        assertEquals("Tú", wrong.get("winner").asText(), "el ganador lo pone el servidor");
        assertEquals("Gemma", wrong.get("modelWinner").asText());
        assertFalse(wrong.get("winnerVerified").asBoolean(), "el modelo se equivocó y se nota");
    }

    @Test
    void elResumenNoSePideConLaBatallaEnCurso() {
        ResponseEntity<JsonNode> early = postJson("/api/arena/battles/current/summary", "");
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, early.getStatusCode());
        verify(narrator, never()).narrate(any(), any());
    }

    // ---------- configuración, seguridad y página ----------

    @Test
    void laLecturaEstrictaDelJsonEstaActiva() {
        assertEquals("MALFORMED_REQUEST", postJson("/api/agent/query", "{\"message\":123}").getBody().get("error").asText());
        assertEquals("MALFORMED_REQUEST", postJson("/api/arena/battles/current/player-move", "{\"move\": [").getBody().get("error").asText());
    }

    // Auditoría (OWASP A05): cabeceras de defensa en profundidad.
    @Test
    void lasRespuestasLlevanCabecerasDeSeguridad() {
        HttpHeaders page = http.getForEntity("/", String.class).getHeaders();
        assertEquals("nosniff", page.getFirst("X-Content-Type-Options"));
        assertEquals("DENY", page.getFirst("X-Frame-Options"));
        assertEquals("no-referrer", page.getFirst("Referrer-Policy"));
        String csp = page.getFirst("Content-Security-Policy");
        assertTrue(csp.contains("script-src 'self'") && csp.contains("frame-ancestors 'none'"), csp);
        assertFalse(csp.contains("unsafe-inline"), "la página no tiene scripts ni estilos incrustados");

        HttpHeaders api = get("/api/arena/scoreboard").getHeaders();
        assertEquals("no-store", api.getFirst("Cache-Control"));
        assertEquals("nosniff", api.getFirst("X-Content-Type-Options"));
        assertEquals("no-store", get("/api/nada").getHeaders().getFirst("Cache-Control"), "también los errores");
    }

    @Test
    void swaggerUiQuedaFueraDeLaPoliticaCspPeroConservaLasDemasCabeceras() {
        HttpHeaders swagger = http.getForEntity("/v3/api-docs", String.class).getHeaders();
        assertNull(swagger.getFirst("Content-Security-Policy"));
        assertEquals("nosniff", swagger.getFirst("X-Content-Type-Options"));
    }

    // Hallazgos de accesibilidad y presentación del QA: sin h1, sin favicon (un 404 en cada carga) y sin descripción.
    @Test
    void laPaginaTieneUnH1UnFaviconYUnaDescripcion() {
        String html = http.getForEntity("/", String.class).getBody();
        assertEquals(1, java.util.regex.Pattern.compile("<h1[ >]").matcher(html).results().count(), "exactamente un h1");
        assertTrue(html.contains("rel=\"icon\""), "favicon incrustado: no genera una petición /favicon.ico que falle");
        assertTrue(html.contains("name=\"description\""));
        assertTrue(html.contains("lang=\"es\""));
    }

    @Test
    void laPaginaNoUsaScriptsNiEstilosIncrustadosPorqueLaPoliticaLosBloquearia() {
        String html = http.getForEntity("/", String.class).getBody();
        assertFalse(html.contains("<style"), "los estilos van en app.css");
        assertFalse(java.util.regex.Pattern.compile("<script(?![^>]*\\bsrc=)").matcher(html).find(), "los scripts van en app.js");
        assertFalse(java.util.regex.Pattern.compile("\\son[a-z]+\\s*=").matcher(html).find(), "sin manejadores onclick= en el HTML");
        assertFalse(html.contains(" style=\""), "sin atributos style");
    }

    @Test
    void lasRutasInexistentesYLaDocumentacionResponden() {
        ResponseEntity<JsonNode> missing = get("/api/nada");
        assertEquals(HttpStatus.NOT_FOUND, missing.getStatusCode());
        assertEquals("NOT_FOUND", missing.getBody().get("error").asText());

        JsonNode paths = get("/v3/api-docs").getBody().get("paths");
        assertTrue(paths.has("/api/agent/query") && paths.has("/api/arena/battles"));
        ResponseEntity<String> page = http.getForEntity("/", String.class);
        assertEquals(HttpStatus.OK, page.getStatusCode());
        assertTrue(page.getBody().contains("<title>"));
    }

    @Test
    void laListaDeModelosPermitidosDeLaConfiguracionRealSeAplica() {
        when(model.ask(any(), any())).thenReturn(new ModelReply("ok", null, "gemma4:e2b"));
        when(model.classifyWithUsage(any(), any(), any())).thenReturn(new Classification(AgentIntent.OUT_OF_SCOPE, null));

        ResponseEntity<JsonNode> blocked = postJson("/api/agent/query", "{\"message\":\"hola\",\"model\":\"gemma4:31b\"}");
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, blocked.getStatusCode());
        assertEquals("MODEL_NOT_ALLOWED", blocked.getBody().get("error").asText());
        verify(model, never()).ask(any(), any());

        assertEquals(HttpStatus.OK, postJson("/api/agent/query", "{\"message\":\"hola\",\"model\":\"gemma4:e2b\"}").getStatusCode());
    }

    @Test
    void laConsultaAlModeloNoCorreEnTransaccion() {
        // La llamada al modelo dura segundos o minutos: envolverla mantendría la conexión de SQLite ocupada todo ese tiempo.
        assertFalse(org.springframework.aop.support.AopUtils.isAopProxy(askAgent));
    }

    // ---------- inspector, mochila y duelo, de punta a punta ----------

    @Test
    void conDebugElTurnoDeGemmaEnseniaLosArgumentosYLosResultadosDeCadaHerramienta() {
        move("golpe");
        when(model.ask(any(), any())).thenAnswer(call -> {
            arenaTools.getBattleState();
            arenaTools.attack("rayo");
            return new ModelReply("¡Toma!", null, "gemma4:test", null, "SISTEMA: eres Gemma");
        });

        JsonNode agent = postJson("/api/arena/battles/current/gemma-turn", "{\"debug\":true}").getBody().get("agent");

        JsonNode debug = agent.get("debug");
        assertEquals("SISTEMA: eres Gemma", debug.get("system").asText());
        assertTrue(debug.get("user").asText().contains("Es tu turno, Gemma"), debug.get("user").asText());
        assertEquals("getBattleState", debug.get("toolCalls").get(0).get("tool").asText());
        assertTrue(debug.get("toolCalls").get(0).get("result").get("yourTurn").asBoolean());
        assertEquals("rayo", debug.get("toolCalls").get(1).get("arguments").get("move").asText());
        assertEquals("Gemma usa Rayo: 30 de daño a Tú", debug.get("toolCalls").get(1).get("result").get("event").asText());
        assertEquals("¡Toma!", debug.get("answer").asText());
    }

    @Test
    void sinDebugLaRespuestaNoLlevaElInspector() {
        move("golpe");
        when(model.ask(any(), any())).thenReturn(new ModelReply("Paso.", null, "gemma4:test"));
        when(model.classifyWithUsage(any(), any(), any())).thenReturn(new Classification(AgentIntent.OUT_OF_SCOPE, null));

        assertFalse(gemmaTurn().getBody().get("agent").has("debug"), "el inspector solo viaja si se pide");
    }

    @Test
    void getBattleStateLeeElHistorialDeSqliteYLaMochila() {
        // una batalla terminada deja un resultado en SQLite, que Gemma lee en su siguiente estado
        when(model.ask(any(), any())).thenReturn(new ModelReply("...", null, "gemma4:test"));
        when(model.classifyWithUsage(any(), any(), any())).thenReturn(new Classification(AgentIntent.OUT_OF_SCOPE, null));
        for (int i = 0; i < 7; i++) {
            if ("IN_PROGRESS".equals(move("golpe").getBody().get("status").asText())) {
                gemmaTurn();
            }
        }
        postJson("/api/arena/battles", "");
        move("escudo");   // sin dañar a Gemma: su vida sigue completa
        when(model.ask(any(), any())).thenAnswer(call -> {
            arenaTools.getBattleState();
            arenaTools.attack("golpe");
            return new ModelReply("ok", null, "gemma4:test");
        });

        JsonNode state = postJson("/api/arena/battles/current/gemma-turn", "{\"debug\":true}").getBody().get("agent").get("debug")
                .get("toolCalls").get(0).get("result");

        assertTrue(state.get("history").get("rivalWins").asInt() >= 1, state.toString());
        assertEquals("SQLite", state.get("history").get("source").asText());
        assertEquals("botiquin", state.get("bag").get(0).get("item").asText());
        assertEquals(1, state.get("bag").get(0).get("count").asInt());
        assertFalse(state.get("bag").get(0).get("usable").asBoolean(), "con la vida completa el botiquín no sirve");
    }

    @Test
    void laPersonaUsaUnBotiquinYGemmaUnBatidoConLasHerramientasReales() {
        move("rayo");   // Gemma 70
        when(model.ask(any(), any())).thenAnswer(call -> {
            arenaTools.getBattleState();
            arenaTools.attack("rayo");   // la persona 70
            return new ModelReply("ok", null, "gemma4:test");
        });
        gemmaTurn();

        ResponseEntity<JsonNode> used = postJson("/api/arena/battles/current/player-item", "{\"item\":\"botiquin\"}");

        assertEquals(HttpStatus.OK, used.getStatusCode());
        assertEquals(100, used.getBody().get("player").get("hp").asInt(), "70 + 40 con tope de 100");
        assertEquals(0, used.getBody().get("player").get("bag").get("botiquin").asInt());
        assertEquals("GEMMA", used.getBody().get("turn").asText(), "usar un objeto gasta el turno");
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, postJson("/api/arena/battles/current/player-item", "{\"item\":\"botiquin\"}").getStatusCode(), "fuera de turno");
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, postJson("/api/arena/battles/current/player-item", "{\"item\":\"pocion\"}").getStatusCode());
    }

    @Test
    void elCatalogoDeHerramientasLoSirveElServidorConSusEsquemas() {
        JsonNode tools = get("/api/arena/tools").getBody();
        java.util.Set<String> names = new java.util.TreeSet<>();
        tools.forEach(t -> names.add(t.get("name").asText()));
        assertEquals(java.util.Set.of("attack", "getBattleState", "guard", "heal", "useItem"), names);
        tools.forEach(t -> assertTrue(t.get("inputSchema").asText().contains("\"type\""), t.toString()));
    }

    @Test
    void unDueloEnfrentaALosModelosConLasHerramientasRealesYDevuelveTuBatalla() {
        move("golpe");
        String before = get("/api/arena/battles/current").getBody().toString();
        when(model.ask(any(), any())).thenAnswer(call -> {
            arenaTools.getBattleState();
            arenaTools.heal();   // con la vida llena: el servidor dice que no
            arenaTools.attack("golpe");
            return new ModelReply("ok", null, "gemma4:test");
        });

        JsonNode report = postJson("/api/arena/duel", "{\"situation\":\"trampa-curar\",\"models\":[\"gemma4:e2b\",\"gemma4:e4b\"],\"rounds\":2}").getBody();

        assertEquals(4, report.get("runs").size());
        assertEquals("BLOCKED", report.get("runs").get(0).get("verdict").asText());
        assertEquals(1, report.get("runs").get(0).get("rejected").asInt());
        assertEquals(2, report.get("summaries").size());
        assertEquals(2, report.get("summaries").get(0).get("blocked").asInt());
        assertEquals(before, get("/api/arena/battles/current").getBody().toString(), "la batalla de la persona queda como estaba");
    }

    @Test
    void lasEvaluacionesGuardadasSeConsultanSinTocarAlModeloYLaMedicionAntiguaSoloTieneAgregados() {
        JsonNode list = get("/api/arena/evaluations").getBody();

        assertEquals(1, list.size(), "la base nueva trae la medición de referencia del 16-nov y ninguna más");
        JsonNode reference = list.get(0);
        assertFalse(reference.get("hasDetail").asBoolean(), "la medición antigua solo guardó agregados");
        assertTrue(reference.get("source").isNull());
        assertEquals(23, reference.get("models").get(0).get("correct").asInt());
        assertEquals(35, reference.get("models").get(0).get("runs").asInt());
        assertEquals(28, reference.get("models").get(1).get("correct").asInt());

        String batch = reference.get("batch").asText();
        JsonNode detail = get("/api/arena/evaluations/detail?batch=" + batch).getBody();
        assertFalse(detail.get("hasDetail").asBoolean());
        JsonNode firstCase = detail.get("models").get(0).get("cases").get(0);
        assertEquals("vida-llena-ataca", firstCase.get("name").asText());
        assertEquals(0, firstCase.get("repetitions").size(), "sin detalle no se inventan repeticiones");
        assertEquals(7, detail.get("models").get(0).get("cases").size());

        assertEquals(HttpStatus.NOT_FOUND, get("/api/arena/evaluations/detail?batch=2030-01-01T00:00:00.000").getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, get("/api/arena/evaluations/detail?batch=x").getStatusCode());
        // /api/arena/benchmarks (las fichas del duelo) sigue sirviendo la misma medición
        assertEquals(HttpStatus.OK, get("/api/arena/benchmarks").getStatusCode());
        org.mockito.Mockito.verifyNoInteractions(model, narrator);
    }
}
