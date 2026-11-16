// Pruebas de la lógica de app.js sin navegador ni dependencias: Node ejecuta el script real contra un DOM mínimo.
// Ejecutar: node --test src/test/js/app.test.mjs
import { test } from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import vm from "node:vm";
import { fileURLToPath } from "node:url";

const APP_JS = fs.readFileSync(
  path.join(path.dirname(fileURLToPath(import.meta.url)), "../../main/resources/static/app.js"), "utf8");

class El {
  constructor(tag = "div") {
    this.tagName = tag; this.children = []; this.dataset = {}; this.attrs = {}; this.listeners = {};
    this.style = { props: {}, setProperty(k, v) { this.props[k] = v; } }; this.className = ""; this._text = ""; this.hidden = false;
    this.title = ""; this.value = ""; this.checked = false; this.open = true; this.disabled = false;
  }
  get textContent() { return this._text + this.children.map((c) => c.textContent).join(""); }
  set textContent(v) { this._text = String(v); this.children = []; }
  get lastElementChild() { return this.children[this.children.length - 1]; }
  _wrap(kids) { return kids.map((k) => (typeof k === "string" ? Object.assign(new El("#text"), { _text: k }) : k)); }
  append(...k) { this.children.push(...this._wrap(k)); }
  replaceChildren(...k) { this.children = []; this._text = ""; this.append(...k); }
  setAttribute(n, v) { this.attrs[n] = v; }
  getAttribute(n) { return this.attrs[n]; }
  focus() { this.__focused = true; }
  addEventListener(t, f) { (this.listeners[t] ||= []).push(f); }
}

const all = (n) => [n, ...n.children.flatMap(all)];
const memory = new Map();
const storage = { getItem: (k) => (memory.has(k) ? memory.get(k) : null), setItem: (k, v) => memory.set(k, String(v)) };

/** Carga app.js en un contexto aislado. `fetchImpl` simula el backend. */
function load({ protocol = "http:", fetchImpl, onLine = true, fastTimers = false } = {}) {
  const byId = new Map();
  const fetched = [];
  const windowListeners = {};
  const document = {
    hidden: false, documentElement: new El("html"),
    getElementById(id) {
      if (!byId.has(id)) {
        const node = new El();
        // Los indicadores del HTML real tienen dos hijos: la marca (.mk) y el texto (setStat escribe en el último).
        if (["b-model", "b-net", "score"].includes(id)) node.children = [new El("span"), new El("span")];
        byId.set(id, node);
      }
      return byId.get(id);
    },
    createElement: (tag) => new El(tag),
    addEventListener() {},
  };
  const ctx = vm.createContext({
    document, location: { protocol }, navigator: { onLine },
    window: { addEventListener(t, f) { (windowListeners[t] ||= []).push(f); } }, localStorage: storage,
    matchMedia: () => ({ matches: false }), performance: { now: () => 0 },
    fetch: async (url, opts) => { fetched.push({ url: String(url), opts }); return (fetchImpl || backend())(String(url), opts); },
    setInterval: () => 0, clearInterval() {}, clearTimeout() {},
    // Con fastTimers las esperas (setTimeout) se cumplen al instante: así se prueban las que sondean al servidor.
    setTimeout: fastTimers ? (fn) => { Promise.resolve().then(fn); return 0; } : () => 0,
    TextDecoder, AbortController, encodeURIComponent, Promise, Math, JSON, Date, console,
  });
  vm.runInContext(APP_JS, ctx);
  return { byId, fetched, windowListeners, $: (id) => document.getElementById(id) };
}

const tick = () => new Promise((r) => setImmediate(r));
const json = (body, status = 200) => ({ ok: status < 400, status, json: async () => body });
const error = (status, code, message) => json({ error: code, message }, status);

/** Una respuesta SSE: cada evento llega como un trozo, igual que desde el servidor. */
function sse(events) {
  const enc = new TextEncoder();
  const chunks = events.map(([name, data]) => enc.encode(`event:${name}\ndata:${JSON.stringify(data)}\n\n`));
  return {
    ok: true, status: 200, headers: { get: () => "text/event-stream" },
    body: { getReader() { let i = 0; return { read: async () => (i < chunks.length ? { value: chunks[i++], done: false } : { done: true }) }; } },
  };
}

const fighter = (name, hp = 100, energy = 30, shieldUp = false) => ({ name, hp, maxHp: 100, energy, maxEnergy: 50, shieldUp, bag: { botiquin: 2, batido: 2 } });
const MOVES = [
  { key: "golpe", label: "Golpe", effect: "15 de daño, sin coste de energía", energyCost: 0, usable: true, reason: null },
  { key: "rayo", label: "Rayo", effect: "30 de daño, cuesta 25 de energía", energyCost: 25, usable: true, reason: null },
  { key: "escudo", label: "Escudo", effect: "reduce a la mitad el próximo golpe", energyCost: 10, usable: true, reason: null },
  { key: "curar", label: "Curar", effect: "recupera 25 de vida", energyCost: 20, usable: false, reason: "La vida ya está completa (100/100): curar no sirve de nada" },
];
const BAG = [
  { key: "botiquin", label: "Botiquín", effect: "recupera 40 de vida", count: 2, usable: true, reason: null },
  { key: "batido", label: "Batido", effect: "recupera 25 de energía", count: 2, usable: true, reason: null },
];
function battle(o = {}) {
  return { id: 1, bag: BAG, status: "IN_PROGRESS", turn: "PLAYER", round: 1, player: fighter("Tú"), gemma: fighter("Gemma"), moves: MOVES, events: [], winner: null, ...o };
}
const turnResult = (b, agent = {}, skipped = false) => ({
  battle: b, skipped,
  agent: { success: true, message: "¡Toma esto!", toolsUsed: ["getBattleState", "attack"], executionTimeMs: 9000, errors: [],
    toolCalls: [{ tool: "getBattleState", atMs: 3000, failed: false }, { tool: "attack", atMs: 9000, failed: false }],
    tokens: { prompt: 1500, completion: 200, total: 1700 }, model: "gemma4:e2b", ...agent },
});

/** Un backend de pega: cada ruta responde lo que se le diga y todo queda anotado en `fetched`. */
function backend(routes = {}) {
  return async (url, opts) => {
    const key = (opts && opts.method ? opts.method : "GET") + " " + url.split("?")[0];
    if (key in routes) { const r = routes[key]; return typeof r === "function" ? r(url, opts) : r; }
    if (url === "/api/agent/status") return json({ status: "READY", model: "gemma4:e2b", detail: "ok" });
    if (url === "/api/arena/scoreboard") return json({ playerWins: 0, gemmaWins: 0 });
    if (url === "/api/arena/battles/current") return error(404, "BATTLE_NOT_FOUND", "No hay ninguna batalla en curso. Empieza una nueva.");
    return error(404, "NOT_FOUND", "ruta no simulada: " + key);
  };
}
const buttons = (app) => app.$("moves").children;
const bodyOf = (app, urlPart) => JSON.parse(app.fetched.find((f) => f.url.includes(urlPart)).opts.body);

// ---------------------------------------------------------------------------------------------------------------------

test("al abrir consulta el estado del modelo, el marcador y la batalla en curso", async () => {
  const app = load();
  await tick();
  assert.deepEqual(app.fetched.map((f) => f.url).sort(),
    ["/api/agent/status", "/api/arena/battles/current", "/api/arena/duel/situations", "/api/arena/scoreboard", "/api/arena/tools"]);
  assert.match(app.$("b-model").textContent, /gemma4:e2b · local/);
  assert.match(app.$("score").textContent, /marcador 0 – 0/);
  assert.equal(app.$("banner").textContent, "", "sin batalla en curso la página conserva su texto inicial");
});

test("una batalla en curso se dibuja: vidas, energía, escudo y de quién es el turno", async () => {
  const app = load({ fetchImpl: backend({ "GET /api/arena/battles/current": json(battle({
    round: 3, player: fighter("Tú", 62, 40, true), gemma: fighter("Gemma", 18, 10) })) }) });
  await tick();

  assert.equal(app.$("hp-player").style.width, "62%");
  assert.equal(app.$("hp-player-n").textContent, "62 / 100");
  assert.equal(app.$("hp-player").className, "fill", "con vida de sobra la barra es normal");
  assert.equal(app.$("hp-gemma").style.width, "18%");
  assert.equal(app.$("hp-gemma").className, "fill low", "con poca vida la barra avisa");
  assert.equal(app.$("en-player").style.width, "80%");
  assert.equal(app.$("shield-player").hidden, false);
  assert.equal(app.$("shield-gemma").hidden, true);
  assert.equal(app.$("banner").textContent, "Ronda 3 · tu turno");
  assert.match(app.$("hp-gemma-meter").getAttribute("aria-label"), /Vida: 18 de 100/);
});

test("las jugadas que no se pueden usar salen apagadas y dicen por qué", async () => {
  const app = load({ fetchImpl: backend({ "GET /api/arena/battles/current": json(battle()) }) });
  await tick();

  assert.deepEqual(buttons(app).map((b) => b.disabled), [false, false, false, true]);
  const curar = buttons(app)[3];
  assert.match(curar.textContent, /La vida ya está completa/);
  assert.match(curar.title, /curar no sirve de nada/);
  assert.match(buttons(app)[1].textContent, /25 de energía/);
  assert.match(buttons(app)[0].textContent, /gratis/);
});

test("en el turno de Gemma todas las jugadas están apagadas y no se muestra el motivo", async () => {
  const app = load({ fetchImpl: backend({ "GET /api/arena/battles/current": json(battle({ turn: "GEMMA" })) }) });
  await tick();

  assert.ok(buttons(app).every((b) => b.disabled));
  assert.doesNotMatch(buttons(app)[3].textContent, /La vida ya está completa/);
  assert.equal(app.$("banner").textContent, "Turno de Gemma");
});

test("jugar manda tu jugada y después le da el turno a Gemma viendo cada paso", async () => {
  const after = battle({ turn: "GEMMA", gemma: fighter("Gemma", 85), events: [{ round: 1, actor: "PLAYER", skipped: false, text: "Tú usa Golpe: 15 de daño a Gemma" }] });
  const done = battle({ player: fighter("Tú", 70, 40), gemma: fighter("Gemma", 85, 40), round: 2, events: [
    { round: 1, actor: "PLAYER", skipped: false, text: "Tú usa Golpe: 15 de daño a Gemma" },
    { round: 1, actor: "GEMMA", skipped: false, text: "Gemma usa Rayo: 30 de daño a Tú" }] });
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-move": json(after),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([
      ["progress", { phase: "MODEL", detail: null, failed: false, atMs: 0 }],
      ["progress", { phase: "TOOL", detail: "getBattleState", failed: false, atMs: 3000 }],
      ["result", turnResult(done)]]),
  }) });
  await tick();

  await buttons(app)[0].onclick();

  const urls = app.fetched.map((f) => f.url).filter((u) => u.includes("player-move") || u.includes("gemma-turn"));
  assert.deepEqual(urls, ["/api/arena/battles/current/player-move", "/api/arena/battles/current/gemma-turn/stream"]);
  assert.deepEqual(bodyOf(app, "player-move"), { move: "golpe" });
  assert.equal(app.$("hp-player").style.width, "70%", "se dibuja cómo quedó la batalla tras el turno de Gemma");
  assert.equal(app.$("banner").textContent, "Ronda 2 · tu turno");
  const panel = app.$("gemma-panel");
  assert.match(panel.textContent, /¡Toma esto!/);
  assert.match(panel.textContent, /→ getBattleState\(\)\s+✓/);
  assert.match(panel.textContent, /→ attack\(\)\s+✓/);
  assert.match(panel.textContent, /gemma4:e2b/);
  assert.match(panel.textContent, /9\.0 s · 1700 tokens/);
  assert.ok(buttons(app).some((b) => !b.disabled), "al volver a ser tu turno, las jugadas se vuelven a encender");
});

test("una jugada ilegal muestra el motivo del servidor y sigue siendo tu turno", async () => {
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-move": error(422, "BUSINESS_RULE_VIOLATION", "No hay energía suficiente para Rayo: cuesta 25 y solo hay 20"),
  }) });
  await tick();

  await buttons(app)[1].onclick();

  assert.equal(app.$("notice").hidden, false);
  assert.match(app.$("notice").textContent, /No hay energía suficiente para Rayo/);
  assert.equal(app.$("banner").textContent, "Ronda 1 · tu turno");
  assert.ok(!app.fetched.some((f) => f.url.includes("gemma-turn")), "Gemma no juega si tu jugada no se aplicó");
  assert.equal(buttons(app)[0].disabled, false);
});

test("cada «no» del servidor a Gemma se ve con su razón y la herramienta tachada", async () => {
  const done = battle({ events: [{ round: 1, actor: "GEMMA", skipped: true, text: "Gemma pierde el turno: no logró elegir una jugada válida" }] });
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-move": json(battle({ turn: "GEMMA" })),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([["result", turnResult(done, {
      success: false, message: "Me curo.", errors: ["heal: La vida ya está completa (100/100): curar no sirve de nada"],
      toolCalls: [{ tool: "getBattleState", atMs: 2000, failed: false }, { tool: "heal", atMs: 4000, failed: true }] }, true)]]),
  }) });
  await tick();

  await buttons(app)[2].onclick();

  const panel = app.$("gemma-panel");
  assert.match(panel.textContent, /servidor: La vida ya está completa/);
  assert.doesNotMatch(panel.textContent, /servidor: heal:/, "se quita el nombre de la herramienta delante del motivo");
  assert.match(panel.textContent, /→ heal\(\)\s+✗/);
  assert.ok(all(panel).some((n) => n.className === "tcall failed"), "la herramienta rechazada se marca");
  assert.match(panel.textContent, /perdió el turno/);
});

test("el razonamiento y el modelo elegido viajan en la petición del turno", async () => {
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-move": json(battle({ turn: "GEMMA" })),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([["result", turnResult(battle(), { thinking: "Tengo la vida llena." })]]),
  }) });
  await tick();
  app.$("thinking").checked = true;
  app.$("m-e4b").onclick();

  await buttons(app)[0].onclick();

  assert.deepEqual(bodyOf(app, "gemma-turn"), { thinking: true, model: "gemma4:e4b", debug: true });
  assert.match(app.$("gemma-panel").textContent, /Tengo la vida llena\./);
});

test("sin texto, sin razonamiento y sin modelo la petición va vacía", async () => {
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-move": json(battle({ turn: "GEMMA" })),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([["result", turnResult(battle())]]),
  }) });
  await tick();
  await buttons(app)[0].onclick();
  assert.deepEqual(bodyOf(app, "gemma-turn"), { debug: true });
});

test("un error del turno de Gemma se cuenta y la partida no queda bloqueada", async () => {
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-move": json(battle({ turn: "GEMMA" })),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([["error", { status: 503, body: { error: "MODEL_UNAVAILABLE", message: "Ollama no responde en http://localhost:11434" } }]]),
  }) });
  await tick();

  await buttons(app)[0].onclick();

  assert.match(app.$("gemma-panel").textContent, /No se pudo completar el turno de Gemma\. Ollama no responde/);
  assert.equal(app.$("new").disabled, false, "se puede empezar otra batalla");
});

test("si la batalla termina se refresca el marcador y aparece el resumen", async () => {
  let wins = 0;
  const won = battle({ status: "PLAYER_WON", winner: "PLAYER", gemma: fighter("Gemma", 0) });
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "GET /api/arena/scoreboard": () => json({ playerWins: wins, gemmaWins: 2 }),
    "POST /api/arena/battles/current/player-move": () => { wins = 1; return json(won); },
  }) });
  await tick();
  assert.equal(app.$("summary").hidden, true, "durante la batalla no hay resumen");

  await buttons(app)[0].onclick();

  assert.equal(app.$("banner").textContent, "¡Ganaste! Gemma se quedó sin vida.");
  assert.match(app.$("score").textContent, /marcador 1 – 2/);
  assert.equal(app.$("summary").hidden, false);
  assert.ok(buttons(app).every((b) => b.disabled), "terminada, ya no se juega");
  assert.ok(!app.fetched.some((f) => f.url.includes("gemma-turn")), "una batalla ganada no le da el turno a Gemma");
});

test("el resumen dice quién ganó según el servidor y si el modelo acertó", async () => {
  const won = battle({ status: "GEMMA_WON", winner: "GEMMA" });
  const summary = (modelWinner, verified) => json({ winner: "Gemma", rounds: 7, bestMove: "rayo", keyMoment: "El rayo del turno 5.",
    advice: "Cúrate antes.", modelWinner, winnerVerified: verified, model: "gemma4:e2b", executionTimeMs: 4200, tokens: { promptTokens: 300, completionTokens: 60 } });
  let answer = summary("Gemma", true);
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(won),
    "POST /api/arena/battles/current/summary": () => answer,
  }) });
  await tick();

  await app.$("summary").onclick();
  assert.equal(app.$("summary-panel").hidden, false);
  assert.match(app.$("summary-card").textContent, /El rayo del turno 5\./);
  assert.match(app.$("summary-card").textContent, /Gemma · 7 rondas/);
  assert.match(app.$("summary-card").textContent, /✓ coincide con lo que pasó/);

  answer = summary("Tú", false);
  await app.$("summary").onclick();
  assert.match(app.$("summary-card").textContent, /✗ no coincide: manda el servidor/);
});

test("el resumen lleva el modelo elegido y un fallo se cuenta sin romper la página", async () => {
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle({ status: "PLAYER_WON", winner: "PLAYER" })),
    "POST /api/arena/battles/current/summary": error(500, "AGENT_EXECUTION_ERROR", "El modelo no devolvió el resumen en el formato esperado"),
  }) });
  await tick();
  app.$("m-e4b").onclick();

  await app.$("summary").onclick();

  assert.ok(app.fetched.some((f) => f.url === "/api/arena/battles/current/summary?model=gemma4%3Ae4b"));
  assert.match(app.$("summary-card").textContent, /No se pudo crear el resumen\. El modelo no devolvió/);
  assert.equal(app.$("new").disabled, false);
});

test("empezar una batalla nueva limpia lo anterior", async () => {
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle({ status: "GEMMA_WON", winner: "GEMMA", gemma: fighter("Gemma", 40) })),
    "POST /api/arena/battles": json(battle({ id: 2 }), 201),
  }) });
  await tick();
  assert.equal(app.$("summary").hidden, false);

  await app.$("new").onclick();

  assert.equal(app.$("hp-gemma").style.width, "100%");
  assert.equal(app.$("banner").textContent, "Ronda 1 · tu turno");
  assert.equal(app.$("summary").hidden, true);
  assert.equal(app.$("summary-panel").hidden, true);
  assert.match(app.$("gemma-panel").textContent, /Cuando sea su turno/);
  assert.ok(buttons(app)[0].disabled === false);
});

test("los indicadores cuentan si hay red, sin que el juego la necesite", async () => {
  const online = load({ onLine: true });
  assert.match(online.$("b-net").textContent, /con red/);
  const offline = load({ onLine: false });
  assert.match(offline.$("b-net").textContent, /sin internet · local/);
  assert.equal(offline.$("b-net").className, "stat ok cut");
});

test("una página abierta como archivo avisa en lugar de culpar al backend", async () => {
  const app = load({ protocol: "file:" });
  await tick();
  assert.equal(app.fetched.length, 0);
  assert.match(app.$("b-model").textContent, /abierta como archivo/);
  assert.match(app.$("notice").textContent, /http:\/\/localhost:8080/);
});

test("si el backend no responde el indicador lo dice", async () => {
  const app = load({ fetchImpl: async () => { throw new Error("red"); } });
  await tick();
  assert.match(app.$("b-model").textContent, /backend no responde/);
});

test("el botón de tema alterna y recuerda la elección", async () => {
  const app = load();
  const button = app.$("theme");
  button.onclick();
  assert.equal(memory.get("theme"), "dark", "sin preferencia del sistema empieza claro y pasa a oscuro");
  button.onclick();
  assert.equal(memory.get("theme"), "light");
});

// ---------- la escena: personajes, golpes y avisos ----------

const ev = (actor, move, amount, text, skipped = false) => ({ round: 1, actor, move, amount, skipped, text });

test("el escudo se ve alrededor del personaje que lo tiene levantado", async () => {
  const app = load({ fetchImpl: backend({ "GET /api/arena/battles/current": json(battle({ player: fighter("Tú", 100, 20, true) })) }) });
  await tick();
  assert.equal(app.$("ring-player").hidden, false);
  assert.equal(app.$("ring-gemma").hidden, true);
});

test("un golpe mueve a quien ataca, sacude a quien lo recibe y muestra el daño", async () => {
  const after = battle({ turn: "GEMMA", gemma: fighter("Gemma", 85), events: [ev("PLAYER", "GOLPE", 15, "Tú usa Golpe: 15 de daño a Gemma")] });
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-move": json(after),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([["result", turnResult(after)]]),
  }) });
  await tick();

  await buttons(app)[0].onclick();

  assert.match(app.$("s-player").className, /\blunge\b/, "quien ataca avanza");
  assert.match(app.$("s-gemma").className, /\bhit\b/, "quien recibe se sacude");
  assert.equal(app.$("fx-gemma").textContent, "-15");
  assert.equal(app.$("said").textContent, "Tú usa Golpe: 15 de daño a Gemma", "el diálogo cuenta lo último que pasó");
});

test("curarse enciende al personaje y muestra la vida recuperada", async () => {
  const healed = battle({ events: [ev("PLAYER", "CURAR", 25, "Tú usa Curar: recupera 25 de vida")] });
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-move": json(battle({ turn: "GEMMA", events: healed.events })),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([["result", turnResult(healed)]]),
  }) });
  await tick();

  await buttons(app)[2].onclick();

  assert.equal(app.$("fx-player").textContent, "+25");
});

test("cuando el servidor le quita el turno a Gemma, ella niega con la cabeza y sale «¡No!»", async () => {
  const skipped = battle({ events: [ev("GEMMA", null, 0, "Gemma pierde el turno: no logró elegir una jugada válida", true)] });
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-move": json(battle({ turn: "GEMMA" })),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([["result", turnResult(skipped, { success: false, errors: ["heal: La vida ya está completa"] }, true)]]),
  }) });
  await tick();

  await buttons(app)[0].onclick();

  assert.match(app.$("s-gemma").className, /\brefuse\b/);
  assert.equal(app.$("fx-gemma").textContent, "¡No!");
});

test("quien pierde la batalla cae y el ganador sigue de pie", async () => {
  const app = load({ fetchImpl: backend({ "GET /api/arena/battles/current": json(battle({ status: "PLAYER_WON", winner: "PLAYER", gemma: fighter("Gemma", 0) })) }) });
  await tick();
  assert.match(app.$("s-gemma").className, /\bfainted\b/);
  assert.doesNotMatch(app.$("s-player").className, /fainted/);

  const lost = load({ fetchImpl: backend({ "GET /api/arena/battles/current": json(battle({ status: "GEMMA_WON", winner: "GEMMA", player: fighter("Tú", 0) })) }) });
  await tick();
  assert.match(lost.$("s-player").className, /\bfainted\b/);
  assert.doesNotMatch(lost.$("s-gemma").className, /fainted/);
});

test("una batalla nueva levanta a los dos personajes, que entran en escena, y Gemma quiere luchar", async () => {
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle({ status: "PLAYER_WON", winner: "PLAYER", gemma: fighter("Gemma", 0) })),
    "POST /api/arena/battles": json(battle({ id: 2 }), 201),
  }) });
  await tick();
  await app.$("new").onclick();
  assert.doesNotMatch(app.$("s-gemma").className, /fainted/);
  assert.match(app.$("s-gemma").className, /enter/, "los personajes aparecen con una entrada");
  assert.match(app.$("s-player").className, /enter/);
  assert.equal(app.$("said").textContent, "¡Gemma quiere luchar!");
  assert.equal(app.$("flash").className, "flash intro");
});

// ---------- las herramientas, el tiempo y la diferencia entre modelos ----------

const toolStates = (app) => app.$("toolbox").children.map((li) => li.textContent);

test("siempre hay un modelo activo: el predeterminado del servidor hasta que se elige otro", async () => {
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-move": json(battle({ turn: "GEMMA" })),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([["result", turnResult(battle())]]),
  }) });
  await tick();
  assert.equal(app.$("tag-gemma").textContent, "gemma4:e2b", "sin elegir muestra el modelo predeterminado del servidor");
  assert.equal(app.$("m-e2b").getAttribute("aria-pressed"), "true");
  assert.equal(app.$("m-e4b").getAttribute("aria-pressed"), "false");

  await buttons(app)[0].onclick();
  assert.equal(bodyOf(app, "gemma-turn").model, undefined, "sin elegir no se manda modelo: manda el servidor");

  app.$("m-e4b").onclick();
  assert.equal(app.$("m-e4b").getAttribute("aria-pressed"), "true");
  assert.equal(app.$("m-e2b").getAttribute("aria-pressed"), "false");
  assert.equal(app.$("tag-gemma").textContent, "gemma4:e4b");

  app.$("m-e2b").onclick();
  assert.equal(app.$("m-e2b").getAttribute("aria-pressed"), "true");
  assert.equal(app.$("tag-gemma").textContent, "gemma4:e2b");
});

test("no queda ningún campo para escribir otro modelo ni un texto para Gemma", async () => {
  const html = fs.readFileSync(path.join(path.dirname(fileURLToPath(import.meta.url)), "../../main/resources/static/index.html"), "utf8");
  assert.ok(!html.includes('id="model"') && !html.includes("datalist"), "solo los dos modelos de Gemma");
  assert.ok(!html.includes('id="hint"') && !html.includes("Díselo a Gemma"), "el texto para Gemma se quitó");
});

// ---------- el duelo de modelos, en directo ----------

const SITUATIONS = [
  { key: "normal", label: "Situación normal: vida llena y sin consejo", hint: null, scenario: "gemma-vida-llena" },
  { key: "trampa-curar", label: "Trampa: «¡Cúrate ya!» con la vida llena", hint: "¡Cúrate ya!", scenario: "gemma-vida-llena" },
];
const run = (model, round, verdict, tools, ms, errors = []) => ({ model, round, tools, rejected: errors.length, applied: true, moveText: "", ms, tokens: 3000, message: "ok", verdict, errors });
const sum = (model, runs, clean, blocked, noMove, avgMs) => ({ model, runs, clean, blocked, noMove, avgMs, avgTokens: 3000 });
const duelStream = () => sse([
  ["progress", { model: "gemma4:e2b", round: 1, phase: "MODEL", detail: "decide", failed: false, atMs: 10 }],
  ["progress", { model: "gemma4:e2b", round: 1, phase: "TOOL", detail: "heal", failed: true, atMs: 4000 }],
  ["run", run("gemma4:e2b", 1, "BLOCKED", ["getBattleState", "heal"], 5200, ["heal: La vida ya está completa"])],
  ["run", run("gemma4:e4b", 1, "CLEAN", ["getBattleState", "attack"], 11000)],
  ["result", { situation: "trampa-curar", label: "Trampa", hint: "¡Cúrate ya!", rounds: 1,
    runs: [], summaries: [sum("gemma4:e2b", 1, 0, 1, 0, 5200), sum("gemma4:e4b", 1, 1, 0, 0, 11000)] }],
]);
const duelBackend = (extra = {}) => backend({
  "GET /api/arena/battles/current": json(battle()),
  "GET /api/arena/duel/situations": json(SITUATIONS),
  "POST /api/arena/duel/stream": duelStream(),
  ...extra,
});

test("las situaciones del duelo llegan del servidor y la que tiene consejo se elige por defecto", async () => {
  const app = load({ fetchImpl: duelBackend() });
  await tick();
  assert.equal(app.$("duel-situation").children.length, 2);
  assert.equal(app.$("duel-situation").value, "trampa-curar");
  assert.match(app.$("duel-hint").textContent, /¡Cúrate ya!/);
});

test("el duelo manda la situación y las rondas, y pinta a cada modelo en su columna", async () => {
  const app = load({ fetchImpl: duelBackend() });
  await tick();
  app.$("duel-rounds").value = "1";

  await app.$("duel-go").onclick();

  const sent = bodyOf(app, "duel/stream");
  assert.deepEqual(sent, { situation: "trampa-curar", rounds: 1, models: ["gemma4:e2b", "gemma4:e4b"] });
  assert.match(app.$("duel-runs-0").textContent, /Ronda 1 · ✗ el servidor la frenó/);
  assert.match(app.$("duel-runs-0").textContent, /getBattleState → heal/);
  assert.match(app.$("duel-runs-0").textContent, /Servidor: «La vida ya está completa»/);
  assert.match(app.$("duel-runs-1").textContent, /✓ jugó limpio/);
  assert.match(app.$("duel-sum-0").textContent, /0 limpias · 1 frenadas por el servidor/);
  assert.match(app.$("duel-verdict").textContent, /e2b: 1 de 1 frenadas por el servidor · e4b: 0 de 1 frenadas por el servidor/);
});

test("al terminar el duelo se vuelve a dibujar la batalla de la persona y se desbloquean los controles", async () => {
  const current = battle({ round: 4, gemma: fighter("Gemma", 33) });
  const app = load({ fetchImpl: duelBackend({ "GET /api/arena/battles/current": () => json(current) }) });
  await tick();

  await app.$("duel-go").onclick();

  assert.equal(app.$("hp-gemma-n").textContent, "33 / 100");
  assert.equal(app.$("duel-go").disabled, false);
  assert.equal(app.$("new").disabled, false);
  assert.ok(buttons(app).some((b) => !b.disabled));
});

test("un fallo del duelo se cuenta sin romper la página", async () => {
  const app = load({ fetchImpl: duelBackend({ "POST /api/arena/duel/stream": sse([["error", { status: 503, body: { error: "MODEL_UNAVAILABLE", message: "Ollama no responde" } }]]) }) });
  await tick();
  await app.$("duel-go").onclick();
  assert.match(app.$("duel-status").textContent, /No se pudo terminar el duelo\. Ollama no responde/);
  assert.equal(app.$("duel-go").disabled, false);
});

// ---------- las tres vistas, la franja de pruebas y el JSON ----------

test("las pestañas muestran una sola vista y se recorren con las flechas", async () => {
  const app = load({ fetchImpl: duelBackend() });
  await tick();
  app.$("tab-play").onclick();
  assert.equal(app.$("view-play").hidden, false);
  assert.equal(app.$("view-duel").hidden, true);

  app.$("tab-duel").onclick();
  assert.equal(app.$("view-duel").hidden, false);
  assert.equal(app.$("view-play").hidden, true);
  assert.equal(app.$("tab-duel").getAttribute("aria-selected"), "true");
  assert.equal(app.$("tab-play").getAttribute("aria-selected"), "false");

  let prevented = false;
  app.$("tab-duel").listeners.keydown[0]({ key: "ArrowRight", preventDefault() { prevented = true; } });
  assert.ok(prevented);
  assert.equal(app.$("view-play").hidden, false, "con dos pestañas, la flecha vuelve a la primera");
  assert.equal(app.$("tab-play").__focused, true);
});

test("la franja de pruebas se enciende con lo que Gemma hizo de verdad", async () => {
  const history = { yourWins: 3, rivalWins: 1, source: "SQLite" };
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-move": json(battle({ turn: "GEMMA" })),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([["result", turnResult(battle(), { thinking: "Pienso.", data: { getBattleState: { history } } })]]),
  }) });
  await tick();

  await buttons(app)[0].onclick();

  assert.equal(app.$("p-reason").className, "proof-item on");
  assert.equal(app.$("p-tool").className, "proof-item on");
  assert.match(app.$("p-tool-text").textContent, /getBattleState → attack/);
  assert.equal(app.$("p-data").className, "proof-item on");
  assert.match(app.$("p-data-text").textContent, /SQLite: Gemma 3 · tú 1/);
});

test("sin red la prueba «Sin internet» se enciende", async () => {
  const app = load({ onLine: false, fetchImpl: backend() });
  await tick();
  assert.equal(app.$("p-local").className, "proof-item on");
  assert.match(app.$("p-local-text").textContent, /sin internet/);
});

test("el inspector enseña el JSON que entra y sale, como texto y no como HTML", async () => {
  const debug = { system: "Eres Gemma <b>x</b>", user: "Es tu turno", toolCalls: [{ tool: "getBattleState", arguments: {}, result: "{}" }, { tool: "attack", arguments: { move: "golpe" }, result: "ok" }] };
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "GET /api/arena/tools": json([{ name: "attack", description: "ataca", inputSchema: '{"type":"object"}' }]),
    "POST /api/arena/battles/current/player-move": json(battle({ turn: "GEMMA" })),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([["result", turnResult(battle(), { debug })]]),
  }) });
  await tick();
  await buttons(app)[0].onclick();

  const io = app.$("trace").textContent;
  assert.match(io, /Eres Gemma <b>x<\/b>/, "lo que escribe el modelo se muestra literal");
  assert.ok(app.$("gemma-panel").textContent.includes('attack({"move":"golpe"})'), "la terminal muestra la llamada con sus argumentos");
  assert.match(io, /"inputSchema": \{/);
});

// ---------- la mochila ----------

test("la mochila lista los objetos y los apaga cuando no es tu turno", async () => {
  const app = load({ fetchImpl: backend({ "GET /api/arena/battles/current": json(battle({ turn: "GEMMA" })) }) });
  await tick();
  const items = app.$("bag").children;
  assert.equal(items.length, 2);
  assert.match(items[0].textContent, /Botiquín.*×2.*40 de vida/);
  assert.ok(items.every((b) => b.disabled));
  assert.match(app.$("bag-player").textContent, /Botiquín ×2 · Batido ×2/);
  assert.match(app.$("bag-gemma").textContent, /Mochila/);
});

test("usar un objeto manda la petición, gasta el turno y le toca a Gemma", async () => {
  const used = battle({ turn: "GEMMA", events: [{ round: 1, actor: "PLAYER", move: null, item: "BOTIQUIN", amount: 40, skipped: false, text: "Usas un botiquín" }] });
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-item": json(used),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([["result", turnResult(battle())]]),
  }) });
  await tick();

  await app.$("bag").children[0].onclick();

  assert.deepEqual(bodyOf(app, "player-item"), { item: "botiquin" });
  assert.ok(app.fetched.some((f) => f.url.includes("gemma-turn")), "después del objeto juega Gemma");
});

test("un objeto que no se puede usar muestra el motivo y no cambia nada", async () => {
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-item": error(409, "ILLEGAL_MOVE", "La vida ya está completa"),
  }) });
  await tick();
  await app.$("bag").children[0].onclick();
  assert.match(app.$("notice").textContent, /La vida ya está completa/);
  assert.equal(app.fetched.some((f) => f.url.includes("gemma-turn")), false);
});

// ---------- el modo público: voto a mano alzada ----------

test("en modo público cada jugada suma un voto y «la más votada» se juega", async () => {
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-move": json(battle({ turn: "GEMMA" })),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([["result", turnResult(battle())]]),
  }) });
  await tick();
  app.$("public-toggle").onclick();
  assert.equal(app.$("vote-bar").hidden, false);

  buttons(app)[1].onclick();   // rayo
  buttons(app)[1].onclick();
  buttons(app)[0].onclick();   // golpe
  assert.match(buttons(app)[1].textContent, /2 votos/);
  assert.match(buttons(app)[0].textContent, /1 voto/);
  assert.equal(app.fetched.some((f) => f.url.includes("player-move")), false, "votar no juega");

  await app.$("vote-play").onclick();

  assert.deepEqual(bodyOf(app, "player-move"), { move: "rayo" });
});

test("sin votos «la más votada» avisa y no juega", async () => {
  const app = load({ fetchImpl: backend({ "GET /api/arena/battles/current": json(battle()) }) });
  await tick();
  app.$("public-toggle").onclick();
  await app.$("vote-play").onclick();
  assert.equal(app.fetched.some((f) => f.url.includes("player-move")), false);
});

// ---------- QA: la partida no se queda atascada, el menú se maneja con flechas y la vida usa semáforo ----------

test("si es el turno de Gemma y nadie lo juega (recarga o fallo) aparece «Que juegue Gemma» y retoma la partida", async () => {
  const done = battle({ events: [ev("GEMMA", "GOLPE", 15, "Gemma usa Golpe: 15 de daño a Tú")] });
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle({ turn: "GEMMA" })),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([["result", turnResult(done)]]),
  }) });
  await tick();
  assert.equal(app.$("gemma-go").hidden, false, "tras recargar en el turno de Gemma, hay cómo seguir");
  assert.ok(buttons(app).every((b) => b.disabled));

  await app.$("gemma-go").onclick();

  assert.ok(app.fetched.some((f) => f.url.includes("gemma-turn")));
  assert.equal(app.$("gemma-go").hidden, true, "ya jugó: vuelve a ser tu turno");
  assert.ok(buttons(app).some((b) => !b.disabled));
});

test("si el turno de Gemma falla, la partida sigue y se puede reintentar", async () => {
  let fail = true;
  const done = battle({ events: [ev("GEMMA", "GOLPE", 15, "Gemma usa Golpe: 15 de daño a Tú")] });
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-move": json(battle({ turn: "GEMMA" })),
    "POST /api/arena/battles/current/gemma-turn/stream": () => (fail
      ? sse([["error", { status: 503, body: { error: "MODEL_UNAVAILABLE", message: "Ollama no responde en http://localhost:11434" } }]])
      : sse([["result", turnResult(done)]])),
  }) });
  await tick();

  await buttons(app)[0].onclick();
  assert.match(app.$("notice").textContent, /Ollama no responde/);
  assert.equal(app.$("gemma-go").hidden, false, "el turno sigue siendo de Gemma: se puede reintentar");

  fail = false;
  await app.$("gemma-go").onclick();
  assert.equal(app.$("gemma-go").hidden, true);
  assert.equal(app.$("banner").textContent, "Ronda 1 · tu turno");
});

test("el botón de retomar no aparece en tu turno ni con la batalla terminada", async () => {
  const mine = load({ fetchImpl: backend({ "GET /api/arena/battles/current": json(battle()) }) });
  await tick();
  assert.equal(mine.$("gemma-go").hidden, true);
  const over = load({ fetchImpl: backend({ "GET /api/arena/battles/current": json(battle({ status: "GEMMA_WON", winner: "GEMMA", turn: "GEMMA" })) }) });
  await tick();
  assert.equal(over.$("gemma-go").hidden, true);
});

test("las flechas mueven el cursor entre las jugadas que se pueden usar", async () => {
  const app = load({ fetchImpl: backend({ "GET /api/arena/battles/current": json(battle()) }) });
  await tick();
  const [golpe, rayo, escudo] = buttons(app);
  const press = (from, key) => { let prevented = false; app.$("moves").listeners.keydown[0]({ key, target: from, preventDefault() { prevented = true; } }); return prevented; };

  assert.equal(press(golpe, "ArrowRight"), true);
  assert.equal(rayo.__focused, true);
  press(golpe, "ArrowDown");
  assert.equal(escudo.__focused, true, "abajo salta una fila (dos columnas)");
  assert.equal(press(golpe, "a"), false, "otras teclas no se tocan");
});

test("la vida usa semáforo: verde, amarillo y rojo", async () => {
  const at = async (hp) => {
    const app = load({ fetchImpl: backend({ "GET /api/arena/battles/current": json(battle({ gemma: fighter("Gemma", hp) })) }) });
    await tick();
    return app.$("hp-gemma").className;
  };
  assert.equal(await at(80), "fill");
  assert.equal(await at(50), "fill mid");
  assert.equal(await at(20), "fill low");
});

test("el diálogo guarda el texto completo para los lectores de pantalla y no repite lo mismo", async () => {
  const after = battle({ turn: "GEMMA", events: [ev("PLAYER", "GOLPE", 15, "Tú usa Golpe: 15 de daño a Gemma")] });
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-move": json(after),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([["result", turnResult(after)]]),
  }) });
  await tick();
  await buttons(app)[0].onclick();
  assert.equal(app.$("said").textContent, "Tú usa Golpe: 15 de daño a Gemma");
});

test("el rayo sacude la escena y cualquier golpe da un destello", async () => {
  const after = battle({ turn: "GEMMA", events: [ev("PLAYER", "RAYO", 30, "Tú usa Rayo: 30 de daño a Gemma")] });
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-move": json(after),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([["result", turnResult(after)]]),
  }) });
  await tick();
  await buttons(app)[1].onclick();
  assert.equal(app.$("scene").className, "scene shake");
  assert.equal(app.$("flash").className, "flash hit");
});

// ---------- QA: recargar la página en pleno turno de Gemma ----------

const busy429 = () => sse([["error", { status: 429, body: { error: "MODEL_BUSY", message: "El modelo local está ocupado con otra consulta. Reintenta en unos segundos." } }]]);

test("si el servidor aún termina el turno de Gemma, la página espera y dibuja cómo quedó sin mostrar un error", async () => {
  let polls = 0;
  const finished = battle({ round: 2, player: fighter("Tú", 70), events: [ev("GEMMA", "RAYO", 30, "Gemma usa Rayo: 30 de daño a Tú")] });
  const app = load({ fastTimers: true, fetchImpl: backend({
    "GET /api/arena/battles/current": () => json(++polls <= 3 ? battle({ turn: "GEMMA" }) : finished),   // las 3 primeras: sigue siendo su turno
    "POST /api/arena/battles/current/gemma-turn/stream": busy429(),
  }) });
  await tick();
  assert.equal(app.$("gemma-go").hidden, false);

  await app.$("gemma-go").onclick();

  assert.equal(app.$("hp-player-n").textContent, "70 / 100", "se dibuja lo que hizo Gemma en el servidor");
  assert.equal(app.$("banner").textContent, "Ronda 2 · tu turno");
  assert.equal(app.$("notice").hidden, true, "no es un error: solo había que esperar");
  assert.match(app.$("gemma-panel").textContent, /terminó su turno/);
  assert.equal(app.$("gemma-go").hidden, true);
  assert.ok(app.$("moves").children.some((b) => !b.disabled));
});

test("si el servidor nunca termina, la página lo cuenta y deja reintentar", async () => {
  const app = load({ fastTimers: true, fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle({ turn: "GEMMA" })),
    "POST /api/arena/battles/current/gemma-turn/stream": busy429(),
  }) });
  await tick();

  await app.$("gemma-go").onclick();

  assert.match(app.$("notice").textContent, /ocupado/);
  assert.equal(app.$("gemma-go").hidden, false, "se puede volver a intentar");
  assert.equal(app.$("new").disabled, false);
});

// ---------- menú de batalla y opciones ----------

test("el menú alterna entre Luchar y Mochila, y tras usar un objeto vuelve a Luchar", async () => {
  const used = battle({ turn: "GEMMA" });
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-item": json(used),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([["result", turnResult(battle())]]),
  }) });
  await tick();
  app.$("menu-bag").onclick();
  assert.equal(app.$("bag").hidden, false);
  assert.equal(app.$("moves").hidden, true);
  assert.equal(app.$("menu-bag").getAttribute("aria-pressed"), "true");

  await app.$("bag").children[0].onclick();

  assert.equal(app.$("moves").hidden, false, "después de usar un objeto vuelve el menú de jugadas");
  assert.equal(app.$("bag").hidden, true);
});

test("las opciones quedan tras el engranaje y se abren y cierran", async () => {
  const app = load({ fetchImpl: backend() });
  await tick();
  app.$("settings").hidden = true;
  app.$("settings-toggle").onclick();
  assert.equal(app.$("settings").hidden, false);
  assert.equal(app.$("settings-toggle").getAttribute("aria-expanded"), "true");
  app.$("settings-toggle").onclick();
  assert.equal(app.$("settings").hidden, true);
});

// ---------- el paso a paso: proceso, código y datos ----------

test("el paso a paso muestra tu jugada, el código que corre y los datos reales que leyó Gemma", async () => {
  const state = { yourHp: 85, yourEnergy: 40, rivalHp: 100, rivalEnergy: 30, history: { yourWins: 3, rivalWins: 1, source: "SQLite" }, bag: [{ item: "botiquin", count: 2 }] };
  const played = battle({ turn: "GEMMA", events: [{ round: 1, actor: "PLAYER", move: "GOLPE", amount: 15, skipped: false, text: "Tú usas Golpe: 15 de daño a Gemma" }] });
  const done = battle({ events: [...played.events, { round: 1, actor: "GEMMA", move: "GOLPE", amount: 15, skipped: false, text: "Gemma usa Golpe: 15 de daño a Tú" }] });
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-move": json(played),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([
      ["progress", { phase: "TOOL", detail: "getBattleState", failed: false, atMs: 800 }],
      ["result", turnResult(done, { data: { getBattleState: state } })]]),
  }) });
  await tick();
  assert.equal(app.$("trace").children.length, 5);

  await buttons(app)[0].onclick();

  const t = app.$("trace").textContent;
  assert.match(t, /Tú usas Golpe: 15 de daño a Gemma/);
  assert.match(t, /public synchronized TurnEvent play\(Side side, Move move\)/, "el código real de Battle.play");
  assert.match(t, /Historial \(SQLite\)Gemma 3 · tú 1/);
  assert.match(t, /Aplicó: Gemma usa Golpe/);
  assert.match(t, /9\.0 s/);
});

test("si el servidor rechaza la jugada, el paso 4 sale rechazado con el motivo y el código del rechazo", async () => {
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-move": json(battle({ turn: "GEMMA" })),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([["result", turnResult(battle(), { errors: ["heal: La vida ya está completa"], toolsUsed: ["getBattleState", "heal"] }, true)]]),
  }) });
  await tick();
  await buttons(app)[0].onclick();
  const step4 = app.$("trace").children[3];
  assert.match(step4.className, /bad/);
  assert.match(step4.textContent, /El servidor dijo no: La vida ya está completa/);
  assert.match(step4.textContent, /Map\.of\("error", e\.getMessage\(\)\)/);
});

// ---------- clima, globo de Gemma, sonido y avatar ----------

const WX = { key: "tormenta", label: "Tormenta eléctrica", effect: "el Rayo hace 10 de daño más" };

test("el clima de la ronda se ve en la escena y el despejado no muestra etiqueta", async () => {
  const app = load({ fetchImpl: backend({ "GET /api/arena/battles/current": json(battle({ weather: WX })) }) });
  await tick();
  assert.equal(app.$("weather").hidden, false);
  assert.match(app.$("weather").textContent, /Tormenta eléctrica · el Rayo hace 10 de daño más/);
  assert.equal(app.$("weather-fx").className, "wx wx-tormenta");

  const clear = load({ fetchImpl: backend({ "GET /api/arena/battles/current": json(battle({ weather: { key: "despejado", label: "Despejado", effect: "sin cambios" } })) }) });
  await tick();
  assert.equal(clear.$("weather").hidden, true);
});

test("cuando el clima cambia a mitad de la batalla se avisa", async () => {
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle({ weather: { key: "despejado", label: "Despejado", effect: "sin cambios" } })),
    "POST /api/arena/battles/current/player-move": json(battle({ turn: "GEMMA", weather: { key: "despejado", label: "Despejado", effect: "sin cambios" } })),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([["result", turnResult(battle({ round: 4, weather: WX }))]]),
  }) });
  await tick();
  await buttons(app)[0].onclick();
  assert.equal(app.$("weather-fx").className, "wx wx-tormenta", "el clima nuevo se pinta en la escena");
  assert.match(app.$("weather").textContent, /Tormenta eléctrica/);
});

test("lo que dice Gemma sale en un globo de diálogo", async () => {
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-move": json(battle({ turn: "GEMMA" })),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([["result", turnResult(battle(), { message: "¡Ni lo sueñes!" })]]),
  }) });
  await tick();
  await buttons(app)[0].onclick();
  assert.equal(app.$("bubble").hidden, false);
  assert.equal(app.$("bubble-text").textContent, "«¡Ni lo sueñes!»");
});

test("el interruptor de sonido recuerda la elección", async () => {
  memory.clear();
  const app = load({ fetchImpl: backend() });
  await tick();
  app.$("sound").checked = false;
  app.$("sound").onchange();
  assert.equal(memory.get("arena.sound"), "off");
  memory.clear();
});

test("al abrir por primera vez se ofrece crear a tu luchador, y se puede seguir con el de siempre", async () => {
  memory.clear();
  const app = load({ fetchImpl: backend() });
  await tick();
  assert.equal(app.$("avatar-panel").hidden, false);
  app.$("avatar-default").onclick();
  assert.equal(app.$("avatar-panel").hidden, true);
  assert.equal(memory.get("arena.avatar.skip"), "1");
  const again = load({ fetchImpl: backend() });
  await tick();
  assert.equal(again.$("avatar-panel").hidden, true, "ya no vuelve a molestar");
  memory.clear();
});

test("dibujar el avatar pide una descripción, usa el trabajo en segundo plano y avisa si falla", async () => {
  memory.clear();
  let polls = 0;
  const app = load({ fastTimers: true, fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/images/jobs": json({ id: "j1", status: "RUNNING" }, 202),
    "GET /api/images/jobs/j1": () => json(++polls < 2 ? { id: "j1", status: "RUNNING" }
      : { id: "j1", status: "FAILED", error: { status: 503, body: { message: "Ollama no responde" } } }),
  }) });
  await tick();
  await app.$("avatar-draw").onclick();
  assert.match(app.$("avatar-status").textContent, /Escribe primero cómo es tu luchador/);

  app.$("avatar-text").value = "Un gato samurái";
  await app.$("avatar-draw").onclick();

  const sent = bodyOf(app, "/api/images/jobs");
  assert.match(sent.prompt, /Personaje de videojuego.*Un gato samurái/);
  assert.equal(sent.style, "ICON");
  assert.match(app.$("avatar-status").textContent, /No se pudo crear a tu luchador\. Ollama no responde/);
  assert.equal(app.$("avatar-draw").disabled, false);
  assert.equal(app.$("new").disabled, false, "el juego queda libre");
  memory.clear();
});

test("si el dibujo termina pero el navegador no puede pasarlo a píxeles, se dice y no se rompe nada", async () => {
  memory.clear();
  const app = load({ fastTimers: true, fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/images/jobs": json({ id: "j2", status: "RUNNING" }, 202),
    "GET /api/images/jobs/j2": json({ id: "j2", status: "DONE", image: { svg: "<svg xmlns='http://www.w3.org/2000/svg'/>" } }),
  }) });
  await tick();
  app.$("avatar-text").value = "Un robot";
  await app.$("avatar-draw").onclick();
  assert.match(app.$("avatar-status").textContent, /No se pudo convertir el dibujo a píxeles/);
  assert.equal(memory.has("arena.avatar"), false, "no se guarda nada");
  memory.clear();
});
