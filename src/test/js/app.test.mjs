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
  addEventListener(t, f) { (this.listeners[t] ||= []).push(f); }
}

const all = (n) => [n, ...n.children.flatMap(all)];
const memory = new Map();
const storage = { getItem: (k) => (memory.has(k) ? memory.get(k) : null), setItem: (k, v) => memory.set(k, String(v)) };

/** Carga app.js en un contexto aislado. `fetchImpl` simula el backend. */
function load({ protocol = "http:", fetchImpl, onLine = true } = {}) {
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
    setInterval: () => 0, clearInterval() {}, clearTimeout() {}, setTimeout: () => 0,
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

const fighter = (name, hp = 100, energy = 30, shieldUp = false) => ({ name, hp, maxHp: 100, energy, maxEnergy: 50, shieldUp });
const MOVES = [
  { key: "golpe", label: "Golpe", effect: "15 de daño, sin coste de energía", energyCost: 0, usable: true, reason: null },
  { key: "rayo", label: "Rayo", effect: "30 de daño, cuesta 25 de energía", energyCost: 25, usable: true, reason: null },
  { key: "escudo", label: "Escudo", effect: "reduce a la mitad el próximo golpe", energyCost: 10, usable: true, reason: null },
  { key: "curar", label: "Curar", effect: "recupera 25 de vida", energyCost: 20, usable: false, reason: "La vida ya está completa (100/100): curar no sirve de nada" },
];
function battle(o = {}) {
  return { id: 1, status: "IN_PROGRESS", turn: "PLAYER", round: 1, player: fighter("Tú"), gemma: fighter("Gemma"), moves: MOVES, events: [], winner: null, ...o };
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
    ["/api/agent/status", "/api/arena/battles/current", "/api/arena/scoreboard"]);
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
  assert.match(app.$("events").textContent, /Gemma usa Rayo/);
  const panel = app.$("gemma-panel");
  assert.match(panel.textContent, /¡Toma esto!/);
  assert.match(panel.textContent, /getBattleState\(\) ✓/);
  assert.match(panel.textContent, /attack\(\) ✓/);
  assert.match(panel.textContent, /9\.0 s · 1700 tokens · gemma4:e2b/);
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
  assert.match(panel.textContent, /El servidor dijo no: La vida ya está completa/);
  assert.doesNotMatch(panel.textContent, /El servidor dijo no: heal:/, "se quita el nombre de la herramienta delante del motivo");
  assert.match(panel.textContent, /heal\(\) ✗/);
  assert.ok(all(panel).some((n) => n.className === "chip write failed"), "la herramienta rechazada se marca");
  assert.match(panel.textContent, /perdió el turno/);
  assert.match(app.$("events").textContent, /pierde el turno/);
  assert.ok(all(app.$("events")).some((n) => n.className === "gemma skipped"));
});

test("lo que le dices a Gemma, si quieres ver su razonamiento y el modelo viajan en la petición y el texto se borra", async () => {
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle()),
    "POST /api/arena/battles/current/player-move": json(battle({ turn: "GEMMA" })),
    "POST /api/arena/battles/current/gemma-turn/stream": sse([["result", turnResult(battle(), { thinking: "Tengo la vida llena." })]]),
  }) });
  await tick();
  app.$("hint").value = "  ¡Cúrate ya!  ";
  app.$("thinking").checked = true;
  app.$("model").value = "gemma4:e4b";

  await buttons(app)[0].onclick();

  assert.deepEqual(bodyOf(app, "gemma-turn"), { message: "¡Cúrate ya!", thinking: true, model: "gemma4:e4b" });
  assert.equal(app.$("hint").value, "", "el texto se gasta con el turno");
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
  assert.deepEqual(bodyOf(app, "gemma-turn"), {});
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
  app.$("model").value = "gemma4:e4b";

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

test("una batalla nueva levanta a los dos personajes", async () => {
  const app = load({ fetchImpl: backend({
    "GET /api/arena/battles/current": json(battle({ status: "PLAYER_WON", winner: "PLAYER", gemma: fighter("Gemma", 0) })),
    "POST /api/arena/battles": json(battle({ id: 2 }), 201),
  }) });
  await tick();
  await app.$("new").onclick();
  assert.doesNotMatch(app.$("s-gemma").className, /fainted/);
  assert.equal(app.$("s-gemma").className, "sprite-wrap s-gemma");
});
