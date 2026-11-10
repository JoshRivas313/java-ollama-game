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
  get innerText() { return this.textContent; }
  get lastElementChild() { return this.children[this.children.length - 1]; }
  _wrap(kids) { return kids.map((k) => (typeof k === "string" ? Object.assign(new El("#text"), { _text: k }) : k)); }
  append(...k) { this.children.push(...this._wrap(k)); }
  prepend(...k) { this.children.unshift(...this._wrap(k)); }
  replaceChildren(...k) { this.children = []; this._text = ""; this.append(...k); }
  setAttribute(n, v) { this.attrs[n] = v; }
  getAttribute(n) { return this.attrs[n]; }
  addEventListener(t, f) { (this.listeners[t] ||= []).push(f); }
  focus() { this.__focused = true; } scrollIntoView(o) { this.__scrolled = o || true; } click() {}
}

/** Carga app.js en un contexto aislado. `fetchImpl` simula el backend; devuelve lo necesario para inspeccionar. */
const memory = new Map();
const storage = { getItem: (k) => (memory.has(k) ? memory.get(k) : null), setItem: (k, v) => memory.set(k, String(v)) };
function load({ voice = {}, protocol = "http:", fetchImpl = async () => json({ status: "READY", model: "gemma4:e4b", detail: "ok" }), onLine = true } = {}) {
  const byId = new Map();
  const documentListeners = {};
  const fetched = [];
  const timeouts = [];
  const timeoutFns = [];
  const perf = { t: 0 };
  const windowListeners = {};
  const navigator = { onLine, mediaDevices: voice.mediaDevices };
  const document = {
    hidden: false, documentElement: new El("html"),
    getElementById(id) {
      if (!byId.has(id)) {
        const node = new El();
        // Los indicadores de estado del HTML real tienen dos hijos: la marca (.mk) y el texto (setStat escribe en el último).
        if (id === "b-model" || id === "b-net") node.children = [new El("span"), new El("span")];
        byId.set(id, node);
      }
      return byId.get(id);
    },
    createElement: (tag) => new El(tag),
    addEventListener(t, f) { (documentListeners[t] ||= []).push(f); },
  };
  const ctx = vm.createContext({
    document, location: { protocol }, navigator,
    window: { addEventListener(t, f) { (windowListeners[t] ||= []).push(f); } }, localStorage: storage,
    matchMedia: () => ({ matches: false }), performance: { now: () => perf.t },
    fetch: async (url, opts) => { fetched.push(String(url)); return fetchImpl(url, opts); },
    setInterval: () => 0, clearInterval() {}, clearTimeout: () => {}, setTimeout: (fn, ms) => { timeouts.push(ms); timeoutFns.push(fn); return timeouts.length; },
    MediaRecorder: voice.MediaRecorder, AudioContext: voice.AudioContext,
    FileReader: class { readAsDataURL() { this.result = "data:image/png;base64,original"; this.onload(); } },
    Blob, TextDecoder, Float32Array, Uint8Array, DataView, ArrayBuffer, encodeURIComponent,
    Intl, Date, console, AbortController, Promise, Map, Set, JSON, Object, String, Number, Boolean, Math, Array, Error,
  });
  vm.runInContext(APP_JS, ctx);
  return { perf, byId, fetched, timeouts, timeoutFns, documentListeners, windowListeners, navigator, document };
}

function json(body, status = 200) {
  return { ok: status < 400, status, json: async () => body };
}
const tick = () => new Promise((r) => setImmediate(r));

test("quitar fondo requiere una foto válida antes de llamar al servidor", async () => {
  const app = load();
  await tick();
  await dom(app, "background-remove").onclick();
  assert.match(dom(app, "result").textContent, /Selecciona primero/);
  dom(app, "background-file").files = [{ type: "image/svg+xml", size: 10 }];
  await dom(app, "background-remove").onclick();
  assert.match(dom(app, "result").textContent, /PNG o JPEG/);
  assert.ok(!app.fetched.includes("/api/images/remove-background"));
});

test("quitar fondo muestra antes y después y descarga un PNG transparente sin sumar tokens", async () => {
  const app = load({ fetchImpl: async (url, opts) => {
    if (url === "/api/images/remove-background") {
      assert.equal(opts.headers["Content-Type"], "image/png");
      return json({ pngBase64: "resultado", model: "u2netp · CPU local", executionTimeMs: 1200 });
    }
    return json({ status: "READY", content: [] });
  } });
  await tick();
  dom(app, "background-file").files = [{ type: "image/png", size: 10 }];
  await dom(app, "background-remove").onclick();
  const result = dom(app, "result");
  assert.match(result.textContent, /Fondo eliminado.*Original.*Sin fondo/s);
  const download = all(result).find((n) => n.download === "foto-sin-fondo.png");
  assert.equal(download.href, "data:image/png;base64,resultado");
  assert.equal(dom(app, "send").disabled, false);
  assert.equal(result.getAttribute("aria-busy"), "false");
  assert.doesNotMatch(result.textContent, /tokens/);
});

test("un recorte sin modelo preparado informa el paso necesario y libera los controles", async () => {
  const app = load({ fetchImpl: async (url) => url === "/api/images/remove-background"
    ? json({ error: "MODEL_UNAVAILABLE", message: "Prepara el modelo local siguiendo README." }, 503)
    : json({ status: "READY", content: [] }) });
  await tick();
  dom(app, "background-file").files = [{ type: "image/jpeg", size: 10 }];
  await dom(app, "background-remove").onclick();
  assert.match(dom(app, "result").textContent, /Prepara el modelo local/);
  assert.equal(dom(app, "background-remove").disabled, false);
});

test("servida por el backend consulta el estado, los productos y las órdenes", async () => {
  const app = load({
    fetchImpl: async (url) => String(url).includes("/status") ? json({ status: "READY", model: "gemma4:e4b" })
      : json({ content: [], page: 0, size: 100, totalElements: 0, totalPages: 0, last: true }),
  });
  await tick(); await tick();

  assert.ok(app.fetched.includes("/api/agent/status"));
  assert.ok(app.fetched.includes("/api/products?size=100"), "pide el inventario paginado con tamaño 100");
  assert.ok(app.fetched.includes("/api/restock-orders?size=20"));
  assert.match(app.byId.get("b-model").textContent, /gemma4:e4b · local/);
});

test("abierta como archivo avisa de la causa real y no llama al backend", async () => {
  for (const protocol of ["file:", "data:"]) {
    const app = load({ protocol });
    await tick();

    assert.deepEqual(app.fetched, [], `${protocol}: no debe intentar hablar con un backend que no la sirve`);
    assert.match(app.byId.get("b-model").textContent, /abierta como archivo/);
    assert.match(app.byId.get("b-model").className, /bad/);
    assert.match(app.byId.get("b-model").title, /localhost:8080/);

    const alert = app.byId.get("main").children[0];
    assert.equal(alert.getAttribute("role"), "alert");
    assert.match(alert.textContent, /abrió como archivo.*http:\/\/localhost:8080/);
    assert.match(app.byId.get("products").textContent, /Sin conexión/);
  }
});

test("si el backend no responde lo dice y reintenta pronto, sin esperar al sondeo de 20 s", async () => {
  const app = load({ fetchImpl: async () => { throw new TypeError("Failed to fetch"); } });
  await tick(); await tick();

  assert.match(app.byId.get("b-model").textContent, /backend no responde/);
  assert.ok(app.timeouts.includes(3000), "programa un reintento a los 3 s: " + app.timeouts);
});

test("al volver a la pestaña actualiza el estado de inmediato", async () => {
  const app = load();
  await tick(); await tick();
  const before = app.fetched.length;

  app.documentListeners["visibilitychange"].forEach((f) => f());
  await tick();

  assert.ok(app.fetched.length > before, "recomprueba al volver a la pestaña");
});

test("un modelo no disponible se distingue de un backend caído", async () => {
  const app = load({ fetchImpl: async (url) => String(url).includes("/status") ? json({ status: "UNAVAILABLE", model: "gemma4:e4b", detail: "Ollama no responde" })
    : json({ content: [], page: 0, size: 100, totalElements: 0, totalPages: 0, last: true }) });
  await tick(); await tick();

  assert.match(app.byId.get("b-model").textContent, /modelo no disponible/);
  assert.equal(app.byId.get("b-model").title, "Ollama no responde");
});

// ---------- marcas en el libro mayor ----------
const PRODUCTS = [
  { name: "Teclado Logitech", stock: 3, minimumStock: 5, price: 80, lowStock: true },
  { name: "Mouse Gamer", stock: 20, minimumStock: 5, price: 30, lowStock: false },
];
const EMPTY_PAGE = { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0, last: true };

/** Backend simulado: `answer` es la respuesta de /query; `orders` lo que devuelve /restock-orders. */
function backend(answer, orders = () => EMPTY_PAGE) {
  return async (url, opts) => {
    url = String(url);
    if (url.includes("/status")) return json({ status: "READY", model: "gemma4:e2b" });
    if (url.includes("/query")) return json(answer());
    if (url.includes("/products")) return json({ ...EMPTY_PAGE, content: PRODUCTS });
    return json(orders());
  };
}
const reply = (data, toolsUsed) => ({ success: true, message: "ok", intent: "X", model: "m", thinking: null,
  toolsUsed, executionTimeMs: 10, data, errors: [] });

function all(node, out = []) { out.push(node); node.children.forEach((c) => all(c, out)); return out; }
const rowsOf = (app) => all(app.byId.get("products")).filter((n) => n.tagName === "tr" && n.children.some((c) => c.tagName === "td"));
async function ask(app, question = "pregunta") {
  app.byId.get("msg").value = question;
  await app.byId.get("send").onclick();
  await tick(); await tick();
}

test("tras una consulta, el inventario marca los productos que tocaron las herramientas", async () => {
  const app = load({ fetchImpl: backend(() => reply({ getProductByName: [{ name: "Teclado Logitech" }] }, ["getProductByName"])) });
  await tick(); await tick();
  assert.ok(rowsOf(app).every((r) => !/touched/.test(r.className)), "antes de preguntar no hay marcas");

  await ask(app);

  const [teclado, mouse] = rowsOf(app);
  assert.match(teclado.className, /touched read/);
  assert.match(teclado.textContent, /CONSULTADO/, "la marca lleva texto: el color no es la única señal");
  assert.doesNotMatch(mouse.className, /touched/);
});

test("un producto que entra en una orden se marca como EN ORDEN, y esa marca gana a la de consulta", async () => {
  const data = { getLowStockProducts: [{ name: "Teclado Logitech" }, { name: "Mouse Gamer" }],
    createRestockOrder: { id: 7, items: [{ productName: "Teclado Logitech", requestedQuantity: 17 }] } };
  const app = load({ fetchImpl: backend(() => reply(data, ["getLowStockProducts", "createRestockOrder"])) });
  await tick(); await tick();

  await ask(app);

  const [teclado, mouse] = rowsOf(app);
  assert.match(teclado.className, /touched write/);
  assert.match(teclado.textContent, /EN ORDEN/);
  assert.doesNotMatch(teclado.textContent, /CONSULTADO/);
  assert.match(mouse.className, /touched read/);
});

test("las marcas son de la última consulta: una pregunta sin herramientas las quita", async () => {
  const answers = [reply({ getProductByName: [{ name: "Mouse Gamer" }] }, ["getProductByName"]), reply({}, [])];
  const app = load({ fetchImpl: backend(() => answers.shift()) });
  await tick(); await tick();

  await ask(app);
  assert.equal(rowsOf(app).filter((r) => /touched/.test(r.className)).length, 1);

  await ask(app);
  assert.equal(rowsOf(app).filter((r) => /touched/.test(r.className)).length, 0);
});

test("el resumen de ventas marca el producto más vendido", async () => {
  const data = { getSalesSummary: { totalSales: 100, bestSellingProduct: { id: 2, name: "Mouse Gamer", unitsSold: 4 } } };
  const app = load({ fetchImpl: backend(() => reply(data, ["getSalesSummary"])) });
  await tick(); await tick();

  await ask(app);

  assert.match(rowsOf(app)[1].className, /touched read/);
});

// ---------- sello NUEVA en las órdenes ----------
const order = (id) => ({ id, status: "PENDING", createdAt: "2026-10-06T20:00:00", items: [{ quantity: 5, productName: "Mouse Gamer" }] });
const stamped = (app) => all(app.byId.get("orders")).filter((n) => n.className === "stamp");
const page = (...orders) => ({ ...EMPTY_PAGE, content: orders });

test("la primera orden de una base vacía también lleva el sello NUEVA", async () => {
  let orders = page();
  const app = load({ fetchImpl: backend(() => { orders = page(order(1)); return reply({}, []); }, () => orders) });
  await tick(); await tick();
  assert.equal(stamped(app).length, 0);

  await ask(app);

  assert.equal(stamped(app).length, 1);
  assert.equal(stamped(app)[0].textContent, "NUEVA");
});

test("solo las órdenes aparecidas tras la pregunta llevan el sello, y la siguiente pregunta lo quita", async () => {
  let orders = page(order(1));
  const app = load({ fetchImpl: backend(() => reply({}, []), () => orders) });
  await tick(); await tick();
  assert.equal(stamped(app).length, 0, "las órdenes que ya existían al abrir no son nuevas");

  orders = page(order(2), order(1));
  await ask(app);
  assert.equal(stamped(app).length, 1, "solo la #2");
  assert.match(all(app.byId.get("orders")).find((n) => /fresh/.test(n.className)).textContent, /#2/);

  await ask(app);
  assert.equal(stamped(app).length, 0, "la pregunta siguiente retira el sello");
});

// ---------- indicador de red: el cable ----------
test("con red el cable está continuo y sin red se corta", async () => {
  const online = load({ onLine: true });
  assert.match(online.byId.get("b-net").className, /\blink\b/);
  assert.doesNotMatch(online.byId.get("b-net").className, /\bcut\b/);
  assert.match(online.byId.get("b-net").textContent, /con red/);

  const offline = load({ onLine: false });
  assert.match(offline.byId.get("b-net").className, /\bcut\b/);
  assert.match(offline.byId.get("b-net").className, /\bok\b/, "sin internet es lo esperado: verde");
  assert.match(offline.byId.get("b-net").textContent, /sin internet · local/);
});

test("al cortarse la red cambia el indicador y se anuncia; la carga inicial no se anuncia", async () => {
  const app = load({ onLine: true });
  assert.equal(app.timeoutFns.length, 0, "la carga inicial no anuncia nada");

  app.navigator.onLine = false;
  app.windowListeners["offline"].forEach((f) => f());
  assert.match(app.byId.get("b-net").className, /\bcut\b/);
  app.timeoutFns.forEach((f) => f());
  assert.match(app.byId.get("live").textContent, /Sin internet\. El agente sigue funcionando en local/);

  app.navigator.onLine = true;
  app.windowListeners["online"].forEach((f) => f());
  assert.match(app.byId.get("b-net").className, /\blink\b/);
  app.timeoutFns.forEach((f) => f());
  assert.match(app.byId.get("live").textContent, /Hay red de nuevo/);
});

// ---------- estado de espera ----------
test("mientras el modelo trabaja se ve el reloj, una barra indeterminada oculta a lectores y el texto de espera", async () => {
  let release;
  const gate = new Promise((r) => { release = r; });
  const base = backend(() => reply({}, []));
  const app = load({ fetchImpl: async (url, opts) => { if (String(url).includes("/query")) await gate; return base(url, opts); } });
  await tick(); await tick();

  app.byId.get("msg").value = "pregunta";
  const pending = app.byId.get("send").onclick();
  await tick();

  const nodes = all(app.byId.get("result"));
  assert.ok(nodes.some((n) => n.className === "clock" && n.textContent === "00:00"));
  assert.equal(nodes.find((n) => n.className === "wait-bar").getAttribute("aria-hidden"), "true");
  assert.match(nodes.find((n) => n.className === "wait-txt").textContent, /Enviando la pregunta al modelo local/);
  assert.equal(app.byId.get("result").getAttribute("aria-busy"), "true");
  assert.equal(app.byId.get("send").disabled, true);

  release(); await pending; await tick();
  assert.equal(app.byId.get("result").getAttribute("aria-busy"), "false");
  assert.ok(!all(app.byId.get("result")).some((n) => n.className === "wait-bar"), "la barra desaparece con la respuesta");
});

// ---------- órdenes con productos omitidos ----------
test("si la orden omitió productos que ya alcanzaban el objetivo, el efecto y los datos lo dicen", async () => {
  const data = { createRestockOrder: { id: 9, items: [{ productName: "Teclado Logitech", requestedQuantity: 17 }],
    skipped: [{ productName: "Mouse Gamer", currentStock: 20, targetStock: 20 }] } };
  const app = load({ fetchImpl: backend(() => reply(data, ["createRestockOrder"])) });
  await tick(); await tick();

  await ask(app);

  const effect = all(app.byId.get("result")).find((n) => /^effect/.test(n.className));
  assert.match(effect.textContent, /Se creó la orden #9 con 1 producto/);
  assert.match(effect.textContent, /Se omitió Mouse Gamer: ya alcanza el objetivo/);
  assert.match(app.byId.get("result").textContent, /omitido: Mouse Gamer \(stock 20, objetivo 20\)/);
});

test("una orden sin omitidos no menciona omisiones", async () => {
  const data = { createRestockOrder: { id: 9, items: [{ productName: "Teclado Logitech", requestedQuantity: 17 }], skipped: [] } };
  const app = load({ fetchImpl: backend(() => reply(data, ["createRestockOrder"])) });
  await tick(); await tick();

  await ask(app);

  assert.doesNotMatch(app.byId.get("result").textContent, /omiti/i);
});

// ---------- línea de tiempo ----------
const bar = (app) => all(app.byId.get("result")).filter((n) => /^tl /.test(n.className));
const timed = (data, toolsUsed, toolCalls, executionTimeMs) => ({ ...reply(data, toolsUsed), toolCalls, executionTimeMs });

test("la línea de tiempo parte el total en modelo, marcas de herramienta y modelo", async () => {
  const answer = timed({}, ["getLowStockProducts", "createRestockOrder"],
    [{ tool: "getLowStockProducts", atMs: 3000, failed: false }, { tool: "createRestockOrder", atMs: 5000, failed: false }], 8000);
  const app = load({ fetchImpl: backend(() => answer) });
  await tick(); await tick();

  await ask(app);

  const segs = bar(app);
  assert.deepEqual(segs.map((n) => n.className.split(" ")[1]), ["model", "read", "model", "write", "model"]);
  assert.match(segs[0].textContent, /decide.*3\.0 s/);
  assert.match(segs[1].textContent, /getLowStockProducts\(\)/);
  assert.match(segs[2].textContent, /lee.*2\.0 s/);
  assert.match(segs[3].textContent, /createRestockOrder\(\)/);
  assert.match(segs[4].textContent, /redacta.*3\.0 s/);
});

test("sin herramientas la línea de tiempo es un solo tramo del modelo", async () => {
  const app = load({ fetchImpl: backend(() => timed({}, [], [], 1500)) });
  await tick(); await tick();

  await ask(app);

  assert.equal(bar(app).length, 1);
  assert.match(bar(app)[0].textContent, /responde.*1\.5 s/);
});

test("una herramienta fallida se marca como fallo en la línea de tiempo", async () => {
  const answer = timed({}, ["createRestockOrder"], [{ tool: "createRestockOrder", atMs: 900, failed: true }], 1200);
  const app = load({ fetchImpl: backend(() => answer) });
  await tick(); await tick();

  await ask(app);

  const mark = bar(app).find((n) => /fail/.test(n.className));
  assert.match(mark.textContent, /createRestockOrder\(\) falló/);
});

test("una respuesta de un servidor anterior, sin toolCalls, sigue mostrándose", async () => {
  const old = reply({}, ["getProductByName"]); delete old.toolCalls;
  const app = load({ fetchImpl: backend(() => old) });
  await tick(); await tick();

  await ask(app);

  assert.ok(bar(app).length >= 1, "no se rompe sin toolCalls");
  assert.match(app.byId.get("result").textContent, /ok/);
});

// ---------- nivel de stock ----------
const levels = (app) => all(app.byId.get("products")).filter((n) => n.className === "lvl-track");
const prop = (node, name) => Number(node.style.props[name]);

test("cada producto lleva una barra de nivel con una escala común y la marca del mínimo", async () => {
  const app = load({ fetchImpl: backend(() => reply({}, [])) });
  await tick(); await tick();

  const [teclado, mouse] = levels(app);
  assert.equal(levels(app).length, 2);
  assert.equal(prop(mouse, "--s"), 1, "el de más stock llena la barra (escala común)");
  assert.equal(prop(teclado, "--s"), 3 / 20);
  assert.equal(prop(teclado, "--m"), 5 / 20);
});

test("lo pendiente en la última orden se dibuja aparte del stock, y la orden más nueva manda", async () => {
  const orders = page({ ...order(2), items: [{ quantity: 17, productName: "Teclado Logitech" }] },
                      { ...order(1), items: [{ quantity: 5, productName: "Teclado Logitech" }] });
  const app = load({ fetchImpl: backend(() => reply({}, []), () => orders) });
  await tick(); await tick(); await tick();

  const teclado = levels(app)[0];
  assert.equal(prop(teclado, "--p"), 17 / 20, "17 de la orden #2, no 22 sumados con la #1");
  assert.equal(prop(teclado, "--s"), 3 / 20, "el stock sigue siendo el real");
  assert.equal(prop(levels(app)[1], "--p"), 0);
});

test("la barra no se anuncia a lectores de pantalla y explica sus cifras al pasar el ratón", async () => {
  const app = load({ fetchImpl: backend(() => reply({}, [])) });
  await tick(); await tick();

  const bars = all(app.byId.get("products")).filter((n) => n.className === "lvl");
  assert.ok(bars.every((b) => b.getAttribute("aria-hidden") === "true"));
  assert.match(bars[0].title, /stock 3 · mínimo 5/);
});

// ---------- consumo de tokens ----------
const withTokens = (tokens) => ({ ...reply({}, []), tokens });
const tokenRows = (app) => all(app.byId.get("result")).filter((n) => n.className === "tk");

test("el paso Consumo muestra la entrada y la salida medidas, con barras proporcionales y el total", async () => {
  const app = load({ fetchImpl: backend(() => withTokens({ prompt: 3000, completion: 600, total: 3600 })) });
  await tick(); await tick();

  await ask(app);

  const [entrada, salida] = tokenRows(app);
  assert.match(entrada.textContent, /Entrada.*3.?000/);
  assert.match(salida.textContent, /Salida.*600/);
  const fill = (row) => Number(all(row).find((n) => n.className === "tk-track").style.props["--w"]);
  assert.equal(fill(entrada), 3000 / 3600);
  assert.equal(fill(salida), 600 / 3600);
  assert.match(app.byId.get("result").textContent, /3.?600 tokens · entrada 3.?000 · salida 600/);
});

test("sin tokens del modelo no se inventa ninguna cifra", async () => {
  const app = load({ fetchImpl: backend(() => withTokens(null)) });
  await tick(); await tick();

  await ask(app);

  assert.equal(tokenRows(app).length, 0);
  assert.match(app.byId.get("result").textContent, /no informó los tokens/);
  assert.doesNotMatch(app.byId.get("result").textContent, /\b0 tokens/);
});

test("el acumulado de la sesión suma las consultas con tokens y no cuenta las que no los traen", async () => {
  const answers = [withTokens({ prompt: 1000, completion: 10, total: 1010 }), withTokens(null), withTokens({ prompt: 2000, completion: 90, total: 2090 })];
  const app = load({ fetchImpl: backend(() => answers.shift()) });
  await tick(); await tick();

  await ask(app);
  assert.match(app.byId.get("result").textContent, /1 consulta · 1.?010 tokens/);
  await ask(app);
  assert.match(app.byId.get("result").textContent, /1 consulta · 1.?010 tokens/, "una consulta sin tokens no suma");
  await ask(app);
  assert.match(app.byId.get("result").textContent, /2 consultas · 3.?100 tokens/);
});

// ---------- costo estimado ----------
test("con tarifas configuradas se muestran los dos costos rotulados como estimación", async () => {
  const answer = { ...withTokens({ prompt: 3000, completion: 600, total: 3600 }),
    cost: { currency: "USD", local: 0.00002, cloud: 0.0123, estimated: true } };
  const app = load({ fetchImpl: backend(() => answer) });
  await tick(); await tick();

  await ask(app);

  const text = app.byId.get("result").textContent;
  assert.match(text, /En tu laptop \(electricidad\): USD 0.00002/);
  assert.match(text, /Los mismos tokens en la nube: USD 0.012/);
  assert.match(text, /Estimado con las tarifas de la configuración; no es un cobro real/);
});

test("sin costo en la respuesta no se muestra ningún importe ni aviso de estimación", async () => {
  const app = load({ fetchImpl: backend(() => withTokens({ prompt: 3000, completion: 600, total: 3600 })) });
  await tick(); await tick();

  await ask(app);

  const text = app.byId.get("result").textContent;
  assert.doesNotMatch(text, /USD|electricidad|en la nube|Estimado/);
});

test("si solo hay una de las dos tarifas se muestra solo ese costo", async () => {
  const answer = { ...withTokens({ prompt: 10, completion: 5, total: 15 }), cost: { currency: "PEN", local: null, cloud: 0.5, estimated: true } };
  const app = load({ fetchImpl: backend(() => answer) });
  await tick(); await tick();

  await ask(app);

  const text = app.byId.get("result").textContent;
  assert.match(text, /en la nube: PEN 0.5/);
  assert.doesNotMatch(text, /electricidad/);
});

// ---------- leer una boleta ----------
const receipt = (over = {}) => ({
  lines: [
    { description: "Teclado Logitech", quantity: 2, unitPrice: 180, lineTotal: 360, match: { productId: 1, productName: "Teclado Logitech" } },
    { description: "Cargador raro", quantity: 1, unitPrice: 50, lineTotal: 50, match: null }],
  declaredTotal: 410, computedTotal: 410, balanced: true, warnings: [], model: "gemma4:e2b", executionTimeMs: 9500,
  tokens: { prompt: 812, completion: 140, total: 952 }, cost: null,
  stages: [{ name: "Modelo", ms: 9300 }, { name: "Verificar", ms: 12 }], ...over });

/** Backend simulado que además recuerda las peticiones de boleta que recibió. */
function receiptBackend(answer, sent = []) {
  return async (url, opts) => {
    url = String(url);
    if (url.includes("/receipts/read")) { sent.push(JSON.parse(opts.body)); const a = answer(); return a.status ? json(a.body, a.status) : json(a); }
    return backend(() => reply({}, []))(url, opts);
  };
}
async function readReceiptWith(app, text) {
  app.document.getElementById("receipt-text").value = text;
  await app.document.getElementById("receipt-read").onclick();
  await tick();
}
const rcText = (app) => app.document.getElementById("result").textContent;

test("una boleta que cuadra muestra el visto bueno, las líneas y el producto del inventario de cada una", async () => {
  const app = load({ fetchImpl: receiptBackend(() => receipt()) });
  await tick(); await tick();

  await readReceiptWith(app, "2 Teclado Logitech 180.00");

  const text = rcText(app);
  assert.match(text, /Cuadra/);
  assert.doesNotMatch(text, /No cuadra/);
  assert.match(text, /Las líneas suman 410.00 · la boleta dice 410.00/);
  assert.match(text, /✓ Teclado Logitech/);
  assert.match(text, /— sin coincidencia/, "una línea que no está en el inventario se dice");
  assert.match(text, /solo lectura: no se registró ninguna venta/);
  assert.equal(all(app.document.getElementById("result")).filter((n) => n.className === "rc-warn").length, 0);
});

test("una boleta que no cuadra muestra el aviso, la diferencia y marca la línea sin coincidencia", async () => {
  const answer = receipt({ declaredTotal: 1230, computedTotal: 870, balanced: false,
    warnings: ["Las líneas suman 870 pero la boleta dice 1230 (diferencia 360)."] });
  const app = load({ fetchImpl: receiptBackend(() => answer) });
  await tick(); await tick();

  await readReceiptWith(app, "texto");

  const text = rcText(app);
  assert.match(text, /No cuadra: revísalo/);
  assert.match(text, /Las líneas suman 870 pero la boleta dice 1230 \(diferencia 360\)/);
  assert.equal((text.match(/Las líneas suman/g) || []).length, 1, "la suma no se repite en dos líneas");
  assert.ok(all(app.document.getElementById("result")).some((n) => n.className === "no-match"), "la fila sin coincidencia se resalta");
  assert.match(all(app.document.getElementById("result")).find((n) => /rc-status/.test(n.className)).className, /warn/);
});

test("si el modelo no encontró el total, la pantalla lo dice en lugar de mostrar un número inventado", async () => {
  const app = load({ fetchImpl: receiptBackend(() => receipt({ declaredTotal: null, balanced: false, warnings: ["El modelo no encontró el total de la boleta"] })) });
  await tick(); await tick();

  await readReceiptWith(app, "texto");

  assert.match(rcText(app), /la boleta dice \(no se encontró total\)/);
});

test("enviar una boleta sin texto no llama al backend y lo explica", async () => {
  const sent = [];
  const app = load({ fetchImpl: receiptBackend(() => receipt(), sent) });
  await tick(); await tick();

  await readReceiptWith(app, "   ");

  assert.equal(sent.length, 0);
  assert.match(rcText(app), /Pega el texto de una boleta primero/);
});

test("envía el texto tal cual y el modelo elegido en la página", async () => {
  const sent = [];
  const app = load({ fetchImpl: receiptBackend(() => receipt(), sent) });
  await tick(); await tick();
  app.document.getElementById("model").value = "gemma4:e2b";

  await readReceiptWith(app, "  2 Teclado 180.00  ");

  assert.deepEqual(sent, [{ text: "2 Teclado 180.00", model: "gemma4:e2b" }]);
});

test("un error del servidor se muestra como alerta con la causa, y el botón vuelve a quedar disponible", async () => {
  const app = load({ fetchImpl: receiptBackend(() => ({ status: 503, body: { success: false, error: "MODEL_UNAVAILABLE", message: "Ollama no responde en http://localhost:11434" } })) });
  await tick(); await tick();

  await readReceiptWith(app, "texto");

  const alert = all(app.document.getElementById("result")).find((n) => n.getAttribute("role") === "alert");
  assert.ok(alert, "hay un aviso con role=alert");
  assert.match(alert.textContent, /El modelo local no está disponible.*Ollama no responde/);
  assert.equal(app.document.getElementById("receipt-read").disabled, false);
  assert.equal(app.document.getElementById("result").getAttribute("aria-busy"), "false");
});

test("mientras lee, el botón queda deshabilitado y se ve la espera", async () => {
  let release;
  const gate = new Promise((r) => { release = r; });
  const base = receiptBackend(() => receipt());
  const app = load({ fetchImpl: async (url, opts) => { if (String(url).includes("/receipts/read")) await gate; return base(url, opts); } });
  await tick(); await tick();

  app.document.getElementById("receipt-text").value = "texto";
  const pending = app.document.getElementById("receipt-read").onclick();
  await tick();
  assert.equal(app.document.getElementById("receipt-read").disabled, true);
  assert.equal(app.document.getElementById("result").getAttribute("aria-busy"), "true");
  assert.match(rcText(app), /leyendo la boleta/);

  release(); await pending; await tick();
  assert.equal(app.document.getElementById("receipt-read").disabled, false);
});

test("los dos ejemplos cargan una boleta en el cuadro de texto", async () => {
  const app = load({ fetchImpl: receiptBackend(() => receipt()) });
  await tick(); await tick();

  app.document.getElementById("receipt-ex1").onclick();
  assert.ok(app.document.getElementById("receipt-text").value.includes("TOTAL S/ 1170.00"));
  assert.ok(app.document.getElementById("receipt-text").value.includes("\n"), "conserva los saltos de línea de la boleta");

  app.document.getElementById("receipt-ex2").onclick();
  assert.ok(app.document.getElementById("receipt-text").value.includes("Delivery"));
  assert.ok(app.document.getElementById("receipt-text").value.includes("1215.00"));
});

// ---------- interfaz depurada: lo que ya no se repite ----------
const titles = (app) => all(app.document.getElementById("result")).filter((n) => n.tagName === "h3").map((n) => n.textContent);
const numbers = (app) => all(app.document.getElementById("result")).filter((n) => n.className === "step-n").map((n) => n.textContent);

test("una consulta de solo lectura no tiene paso Efecto: la numeración se ajusta y la respuesta dice que fue solo lectura", async () => {
  const app = load({ fetchImpl: backend(() => timed({ getProductByName: [{ name: "Teclado Logitech" }] }, ["getProductByName"], [{ tool: "getProductByName", atMs: 900, failed: false }], 1500)) });
  await tick(); await tick();

  await ask(app);

  assert.deepEqual(titles(app), ["Decisión", "Datos", "Respuesta", "Consumo"]);
  assert.deepEqual(numbers(app), ["02", "03", "04", "05"], "sin saltos de número");
  const meta = all(app.document.getElementById("result")).find((n) => n.className === "meta");
  assert.match(meta.textContent, /solo lectura/);
  assert.doesNotMatch(meta.textContent, /⏱/, "el tiempo total ya está en la línea de tiempo");
});

test("una consulta que escribe sí tiene paso Efecto y no se llama solo lectura", async () => {
  const data = { createRestockOrder: { id: 3, items: [{ productName: "Webcam HD", requestedQuantity: 16 }], skipped: [] } };
  const app = load({ fetchImpl: backend(() => timed(data, ["createRestockOrder"], [{ tool: "createRestockOrder", atMs: 900, failed: false }], 1500)) });
  await tick(); await tick();

  await ask(app);

  assert.deepEqual(titles(app), ["Decisión", "Datos", "Efecto", "Respuesta", "Consumo"]);
  assert.deepEqual(numbers(app), ["02", "03", "04", "05", "06"]);
  const meta = all(app.document.getElementById("result")).find((n) => n.className === "meta");
  assert.doesNotMatch(meta.textContent, /solo lectura/);
});

test("el tiempo total sale una vez, en el título de la línea de tiempo, y el nombre de la herramienta no se repite a la vista", async () => {
  const app = load({ fetchImpl: backend(() => timed({}, ["getLowStockProducts"], [{ tool: "getLowStockProducts", atMs: 3000, failed: false }], 8000)) });
  await tick(); await tick();

  await ask(app);

  const nodes = all(app.document.getElementById("result"));
  assert.match(nodes.find((n) => n.className === "tl-h").textContent, /Dónde se fue el tiempo · 8\.0 s/);
  const mark = nodes.find((n) => /^tl read/.test(n.className));
  const visible = all(mark).filter((n) => n.className === "tl-l" || n.className === "tl-t");
  assert.equal(visible.length, 0, "la marca de herramienta no muestra texto");
  assert.ok(all(mark).some((n) => n.className === "sr-only" && n.textContent === "getLowStockProducts()"), "pero un lector de pantalla sí la oye");
});

test("el consumo muestra una línea resumen y deja el detalle dentro de un desplegable", async () => {
  const answer = { ...reply({}, []), tokens: { prompt: 2112, completion: 95, total: 2207 } };
  const app = load({ fetchImpl: backend(() => answer) });
  await tick(); await tick();

  await ask(app);

  const details = all(app.document.getElementById("result")).find((n) => n.className === "consumo");
  assert.equal(details.tagName, "details");
  const summary = details.children[0];
  assert.equal(summary.tagName, "summary");
  assert.match(summary.textContent, /2.?207 tokens · entrada 2.?112 · salida 95/);
  assert.ok(all(details).some((n) => n.className === "tk-list"), "las barras están dentro del desplegable");
});

// ---------- comparación con lo esperado ----------
const cmpText = (app) => (all(app.document.getElementById("result")).find((n) => n.className === "cmp") || { textContent: "" }).textContent;

test("si las herramientas coinciden con lo esperado solo se dice que coincide, sin repetir sus nombres", async () => {
  const app = load({ fetchImpl: backend(() => reply({ getLowStockProducts: [] }, ["getLowStockProducts"])) });
  await tick(); await tick();

  await ask(app, "¿Qué productos tienen stock crítico?");

  assert.equal(cmpText(app), "✓ Coincide con lo esperado");
});

test("si difieren se detalla lo esperado y lo real y se nombra el tipo de error", async () => {
  const app = load({ fetchImpl: backend(() => reply({ createRestockOrder: { id: 1, items: [], skipped: [] } }, ["createRestockOrder"])) });
  await tick(); await tick();

  await ask(app, "¿Qué productos tienen stock crítico?");

  const text = cmpText(app);
  assert.match(text, /esperado getLowStockProducts\(\)/);
  assert.match(text, /real createRestockOrder\(\)/);
  assert.match(text, /✗ WRONG_TOOL · eligió otra herramienta/);
});

test("cada tipo de error de herramienta se explica en palabras", async () => {
  for (const [tools, code, words] of [
    [[], "MISSING_TOOL", /no usó una herramienta necesaria/],
    [["getLowStockProducts", "createRestockOrder"], "UNNECESSARY_TOOL", /usó una herramienta de más/]
  ]) {
    const app = load({ fetchImpl: backend(() => reply({}, tools)) });
    await tick(); await tick();
    await ask(app, "Repón todos los productos hasta 2 unidades.");
    assert.match(cmpText(app), new RegExp("✗ " + code));
    assert.match(cmpText(app), words);
  }
});

test("sin herramientas el consumo aclara que fueron dos llamadas: responder y clasificar", async () => {
  const app = load({ fetchImpl: backend(() => withTokens({ prompt: 1104, completion: 24, total: 1128 })) });
  await tick(); await tick();
  await ask(app, "¿Cuál es la capital de Francia?");
  assert.match(app.byId.get("result").textContent, /dos llamadas al modelo: responder y clasificar/);
});

test("una pregunta que no es de los ejemplos no muestra comparación", async () => {
  const app = load({ fetchImpl: backend(() => reply({}, [])) });
  await tick(); await tick();

  await ask(app, "una pregunta libre");

  assert.equal(cmpText(app), "");
});

// ---------- voz ----------
/** Micrófono, grabadora y decodificador simulados; `log` deja ver qué hizo la página con ellos. */
function fakeVoice({ samples = new Float32Array(48000).fill(0.25), rate = 48000, denyWith = null } = {}) {
  const log = { stopped: 0, recorders: [] };
  const track = { stop() { log.stopped++; } };
  class Recorder {
    constructor() { log.recorders.push(this); this.mimeType = "audio/webm"; }
    start() { this.started = true; }
    stop() { this.ondataavailable({ data: new Blob([new Uint8Array([1, 2, 3])]) }); this.onstop(); }
  }
  class Ctx {
    async decodeAudioData() { return { numberOfChannels: 1, length: samples.length, sampleRate: rate, getChannelData: () => samples }; }
    close() {}
  }
  const mediaDevices = { getUserMedia: async () => { if (denyWith) { const e = new Error("x"); e.name = denyWith; throw e; } return { getTracks: () => [track] }; } };
  return { voice: { mediaDevices, MediaRecorder: Recorder, AudioContext: Ctx }, log };
}
/** Backend que contesta a la transcripción y recuerda lo recibido. */
function voiceBackend(answer, posted = []) {
  return async (url, opts) => {
    url = String(url);
    if (url.includes("/voice/transcribe")) { posted.push({ url, headers: opts.headers, body: opts.body }); const a = answer(); return a.status ? json(a.body, a.status) : json(a); }
    return backend(() => reply({}, []))(url, opts);
  };
}
const rec = (app) => app.document.getElementById("rec");
const note = (app) => app.document.getElementById("voice-note");
async function speak(app) {
  await rec(app).onclick();           // empieza a grabar
  await rec(app).onclick();           // detiene: se transcribe
  for (let i = 0; i < 4; i++) await tick();
}

test("grabar y detener envía un WAV de 16 kHz mono y deja el texto en la caja de pregunta SIN enviarlo", async () => {
  const { voice, log } = fakeVoice();
  const posted = [], urls = [];
  const app = load({ voice, fetchImpl: async (u, o) => { urls.push(String(u)); return voiceBackend(() => ({ text: "cuántas unidades quedan del teclado", model: "gemma4:e2b", executionTimeMs: 4000 }), posted)(u, o); } });
  await tick(); await tick();

  await speak(app);

  assert.equal(posted.length, 1);
  assert.equal(posted[0].url, "/api/voice/transcribe");
  assert.equal(posted[0].headers["Content-Type"], "audio/wav");
  const wav = posted[0].body, v = new DataView(wav.buffer, wav.byteOffset, wav.byteLength);
  const tag = (at) => String.fromCharCode(wav[at], wav[at + 1], wav[at + 2], wav[at + 3]);
  assert.deepEqual([tag(0), tag(8), tag(12), tag(36)], ["RIFF", "WAVE", "fmt ", "data"]);
  assert.equal(v.getUint32(24, true), 16000, "16 kHz");
  assert.equal(v.getUint16(22, true), 1, "mono");
  assert.equal(v.getUint16(34, true), 16, "16 bits");
  assert.equal(v.getUint32(40, true), 32000, "un segundo a 48 kHz queda en 16.000 muestras de 2 bytes");
  assert.equal(wav.length, 44 + 32000);
  assert.equal(v.getInt16(44, true), 8192, "0,25 de amplitud es 8192 en 16 bits");

  assert.equal(app.document.getElementById("msg").value, "cuántas unidades quedan del teclado");
  assert.ok(!urls.some((u) => u.includes("/agent/query")), "la pregunta NO se envía sola: el usuario la revisa");
  assert.match(note(app).textContent, /Revisa el texto y pulsa Preguntar/);
  assert.equal(log.stopped, 1, "el micrófono se apaga al terminar");
  assert.equal(rec(app).textContent, "Hablar");
  assert.equal(rec(app).disabled, false);
});

test("mientras graba el botón cambia a Detener con aria-pressed, y el aviso dice que el audio no sale del equipo", async () => {
  const { voice } = fakeVoice();
  const app = load({ voice, fetchImpl: voiceBackend(() => ({ text: "x", model: "m", executionTimeMs: 1 })) });
  await tick(); await tick();

  await rec(app).onclick();

  assert.match(rec(app).textContent, /Detener/);
  assert.equal(rec(app).getAttribute("aria-pressed"), "true");
  assert.match(rec(app).className, /\bon\b/);
  assert.match(note(app).textContent, /el audio no sale de él/);
  assert.equal(note(app).hidden, false);
});

test("sin permiso de micrófono lo explica y el botón sigue disponible", async () => {
  const { voice, log } = fakeVoice({ denyWith: "NotAllowedError" });
  const posted = [];
  const app = load({ voice, fetchImpl: voiceBackend(() => ({ text: "x" }), posted) });
  await tick(); await tick();

  await rec(app).onclick();

  assert.match(note(app).textContent, /No hay permiso para usar el micrófono/);
  assert.doesNotMatch(rec(app).textContent, /Detener|Transcribiendo/, "el botón no se queda en un estado de grabación");
  assert.equal(rec(app).disabled, false);
  assert.equal(log.recorders.length, 0, "no llegó a grabar");
  assert.equal(posted.length, 0);
});

test("sin micrófono conectado lo dice con otro mensaje distinto al del permiso", async () => {
  const { voice } = fakeVoice({ denyWith: "NotFoundError" });
  const app = load({ voice, fetchImpl: voiceBackend(() => ({ text: "x" })) });
  await tick(); await tick();

  await rec(app).onclick();

  assert.match(note(app).textContent, /No se encontró ningún micrófono/);
});

test("si el modelo no entendió nada se dice y no se toca la pregunta que ya había escrita", async () => {
  const { voice } = fakeVoice();
  const app = load({ voice, fetchImpl: voiceBackend(() => ({ text: "", model: "m", executionTimeMs: 1 })) });
  await tick(); await tick();
  app.document.getElementById("msg").value = "lo que ya había escrito";

  await speak(app);

  assert.match(note(app).textContent, /No se entendió nada/);
  assert.equal(app.document.getElementById("msg").value, "lo que ya había escrito");
  assert.equal(rec(app).textContent, "Hablar");
});

test("un error del servidor se muestra con su causa y el botón vuelve a estar disponible", async () => {
  const { voice } = fakeVoice();
  const app = load({ voice, fetchImpl: voiceBackend(() => ({ status: 429, body: { success: false, error: "MODEL_BUSY", message: "El modelo local está ocupado con otra consulta." } })) });
  await tick(); await tick();

  await speak(app);

  assert.match(note(app).textContent, /El modelo está ocupado/);
  assert.equal(rec(app).disabled, false);
  assert.equal(rec(app).textContent, "Hablar");
  assert.equal(app.document.getElementById("msg").value, "", "no se escribió nada en la pregunta");
});

test("envía el modelo elegido en la página como parámetro", async () => {
  const { voice } = fakeVoice();
  const posted = [];
  const app = load({ voice, fetchImpl: voiceBackend(() => ({ text: "hola", model: "gemma4:e2b", executionTimeMs: 1 }), posted) });
  await tick(); await tick();
  app.document.getElementById("model").value = "gemma4:e2b";

  await speak(app);

  assert.equal(posted[0].url, "/api/voice/transcribe?model=gemma4%3Ae2b");
});

test("la grabación se corta sola a los 30 segundos para no ocupar al modelo con un audio larguísimo", async () => {
  const { voice, log } = fakeVoice();
  const posted = [];
  const app = load({ voice, fetchImpl: voiceBackend(() => ({ text: "hola", model: "m", executionTimeMs: 1 }), posted) });
  await tick(); await tick();

  await rec(app).onclick();
  const at = app.timeouts.lastIndexOf(30000);
  assert.ok(at >= 0, "programa el corte a los 30 s: " + app.timeouts);
  app.timeoutFns[at]();
  for (let i = 0; i < 4; i++) await tick();

  assert.equal(posted.length, 1, "al cortarse se transcribe lo grabado");
  assert.equal(log.stopped, 1);
});

test("un audio estéreo a 44,1 kHz se mezcla a mono y baja a 16 kHz", async () => {
  const left = new Float32Array(44100).fill(0.5), right = new Float32Array(44100).fill(-0.5);
  const { voice } = fakeVoice();
  voice.AudioContext = class { async decodeAudioData() { return { numberOfChannels: 2, length: 44100, sampleRate: 44100, getChannelData: (c) => (c ? right : left) }; } close() {} };
  const posted = [];
  const app = load({ voice, fetchImpl: voiceBackend(() => ({ text: "hola", model: "m", executionTimeMs: 1 }), posted) });
  await tick(); await tick();

  await speak(app);

  const wav = posted[0].body, v = new DataView(wav.buffer, wav.byteOffset, wav.byteLength);
  assert.equal(v.getUint32(40, true), 16000 * 2, "un segundo a 16 kHz");
  assert.equal(v.getInt16(44, true), 0, "izquierdo y derecho opuestos se anulan al mezclar a mono");
});

test("sin soporte del navegador el botón queda deshabilitado y lo explica, y la página no falla", async () => {
  const app = load({ fetchImpl: voiceBackend(() => ({ text: "x" })) });
  await tick(); await tick();

  assert.equal(rec(app).disabled, true);
  assert.match(rec(app).title, /no puede grabar audio/);
});

test("una página abierta como archivo no ofrece el micrófono y dice cómo abrirla bien", async () => {
  const { voice } = fakeVoice();
  const app = load({ voice, protocol: "file:" });
  await tick();

  assert.equal(rec(app).disabled, true);
  assert.match(rec(app).title, /localhost:8080/);
});

test("mientras el agente responde, Hablar queda deshabilitado porque el modelo atiende una cosa a la vez", async () => {
  const { voice } = fakeVoice();
  let release;
  const gate = new Promise((r) => { release = r; });
  const base = backend(() => reply({}, []));
  const app = load({ voice, fetchImpl: async (u, o) => { if (String(u).includes("/agent/query")) await gate; return base(u, o); } });
  await tick(); await tick();

  app.document.getElementById("msg").value = "pregunta";
  const pending = app.document.getElementById("send").onclick();
  await tick();
  assert.equal(rec(app).disabled, true);

  release(); await pending; await tick();
  assert.equal(rec(app).disabled, false);
});

// ---------- hallazgos de la ronda 1 de usabilidad ----------
test("al terminar de leer una boleta su resultado se lleva a la vista y recibe el foco, como la respuesta principal", async () => {
  const app = load({ fetchImpl: receiptBackend(() => receipt()) });
  await tick(); await tick();

  await readReceiptWith(app, "texto");

  const out = app.document.getElementById("result");
  assert.ok(out.__scrolled, "se desplaza hasta el resultado");
  assert.equal(out.__focused, true, "recibe el foco para que el teclado y los lectores de pantalla sigan ahí");
  assert.equal(out.getAttribute("tabindex"), undefined, "el atributo lo pone el HTML, no el script");
});

test("también un error de la boleta se lleva a la vista", async () => {
  const app = load({ fetchImpl: receiptBackend(() => ({ status: 503, body: { success: false, error: "MODEL_UNAVAILABLE", message: "Ollama apagado" } })) });
  await tick(); await tick();

  await readReceiptWith(app, "texto");

  assert.ok(app.document.getElementById("result").__scrolled);
});

test("el anuncio para lectores de pantalla recorta una respuesta larga y deja intacta una corta", async () => {
  const larga = "x".repeat(400), corta = "Hay 3 unidades.";
  const answers = [{ ...reply({}, ["getProductByName"]), message: larga }, { ...reply({}, ["getProductByName"]), message: corta }];
  const app = load({ fetchImpl: backend(() => answers.shift()) });
  await tick(); await tick();

  await ask(app);
  app.timeoutFns.forEach((f) => f());
  const dicho = app.document.getElementById("live").textContent;
  assert.ok(dicho.length < 220, "no lee 400 caracteres: " + dicho.length);
  assert.ok(dicho.endsWith("…"));

  await ask(app);
  app.timeoutFns.forEach((f) => f());
  assert.ok(app.document.getElementById("live").textContent.endsWith(corta));
});

// ---------- crear una imagen ----------
const SVG = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 400 300"><circle cx="200" cy="150" r="80" fill="#ff8800"/></svg>';
const drawing = (over = {}) => ({ svg: SVG, model: "gemma4:e2b", removed: 0, executionTimeMs: 54000,
  tokens: { prompt: 150, completion: 700, total: 850 }, cost: null,
  stages: [{ name: "Modelo", ms: 53900 }, { name: "Reconstruir SVG", ms: 4 }], ...over });

/** Backend simulado que además recuerda las peticiones de dibujo que recibió. */
function imageBackend(answer, sent = []) {
  return async (url, opts) => {
    url = String(url);
    // El dibujo corre en segundo plano: se pide, y se pregunta cómo va. Un error HTTP simulado equivale a un trabajo FAILED con ese error.
    if (url.endsWith("/images/jobs") && opts && opts.method === "POST") { sent.push(JSON.parse(opts.body)); return json({ id: "j1", status: "RUNNING", elapsedMs: 0 }, 202); }
    if (url.includes("/images/jobs/") && (!opts || !opts.method)) {
      const a = answer();
      return a.status ? json({ id: "j1", status: "FAILED", elapsedMs: 5, error: { status: a.status, body: a.body } })
                      : json({ id: "j1", status: "DONE", elapsedMs: a.executionTimeMs, image: a });
    }
    if (url.includes("/images/jobs/") && opts.method === "DELETE") return { ok: true, status: 204, json: async () => null };
    return backend(() => reply({}, []))(url, opts);
  };
}
const dom = (app, id) => app.document.getElementById(id);
const imgOf = (app) => all(dom(app, "result")).find((n) => n.tagName === "img");
async function drawWith(app, text) {
  dom(app, "image-text").value = text;
  await dom(app, "image-draw").onclick();
  await tick();
}

test("un dibujo se muestra dentro de un img con el SVG como data URI y NUNCA como HTML", async () => {
  const app = load({ fetchImpl: imageBackend(() => drawing()) });
  await tick(); await tick();

  await drawWith(app, "un sol naranja");

  const img = imgOf(app);
  assert.ok(img.src.startsWith("data:image/svg+xml;charset=utf-8,"), img.src.slice(0, 60));
  const cuerpo = img.src.slice("data:image/svg+xml;charset=utf-8,".length);
  assert.equal(decodeURIComponent(cuerpo), SVG, "el SVG viaja intacto");
  for (const crudo of ["<", ">", '"', "#", " "]) assert.ok(!cuerpo.includes(crudo), "va codificado: no queda '" + crudo + "' sin codificar");
  assert.match(img.alt, /Dibujo creado a partir de: un sol naranja/);
  assert.ok(!all(dom(app, "result")).some((n) => n.tagName === "svg" || n.tagName === "circle"), "el SVG no se inserta en el documento");
  assert.match(dom(app, "result").textContent, /54 s.*gemma4:e2b.*puede salir imperfecto/);
});

test("el dibujo se puede descargar como SVG con el mismo contenido", async () => {
  const app = load({ fetchImpl: imageBackend(() => drawing()) });
  await tick(); await tick();

  await drawWith(app, "un sol");

  const dl = all(dom(app, "result")).find((n) => n.tagName === "a");
  assert.equal(dl.download, "dibujo.svg");
  assert.equal(dl.href, imgOf(app).src);
  assert.match(dl.textContent, /Descargar SVG/);
});

test("avisa de las piezas que el servidor descartó por seguridad y no dice nada si no descartó ninguna", async () => {
  const answers = [drawing({ removed: 3 }), drawing({ removed: 0 })];
  const app = load({ fetchImpl: imageBackend(() => answers.shift()) });
  await tick(); await tick();

  await drawWith(app, "un sol");
  assert.match(dom(app, "result").textContent, /se descartaron 3 elemento\(s\)/);

  await drawWith(app, "un sol");
  assert.doesNotMatch(dom(app, "result").textContent, /descartaron/);
});

test("envía la descripción sin espacios sobrantes y el modelo elegido en la página", async () => {
  const sent = [];
  const app = load({ fetchImpl: imageBackend(() => drawing(), sent) });
  await tick(); await tick();
  dom(app, "model").value = "gemma4:e2b";

  await drawWith(app, "   un paisaje  ");

  assert.deepEqual(sent, [{ prompt: "un paisaje", model: "gemma4:e2b" }]);
});

test("una descripción vacía no llama al backend y lo explica", async () => {
  const sent = [];
  const app = load({ fetchImpl: imageBackend(() => drawing(), sent) });
  await tick(); await tick();

  await drawWith(app, "   ");

  assert.equal(sent.length, 0);
  assert.match(dom(app, "result").textContent, /Describe primero qué quieres dibujar/);
});

test("si el modelo no devolvió un dibujo utilizable se dice con un título claro y la causa", async () => {
  const app = load({ fetchImpl: imageBackend(() => ({ status: 422, body: { success: false, error: "BUSINESS_RULE_VIOLATION", message: "El modelo no devolvió un dibujo SVG. Prueba con otra descripción." } })) });
  await tick(); await tick();

  await drawWith(app, "un sol");

  const alert = all(dom(app, "result")).find((n) => n.getAttribute("role") === "alert");
  assert.match(alert.textContent, /No se pudo crear el dibujo\. El modelo no devolvió un dibujo SVG/);
  assert.doesNotMatch(alert.textContent, /El negocio no acepta/, "no usa el título genérico de reglas de negocio");
});

test("otros errores del servidor usan el mensaje común (modelo no disponible, ocupado)", async () => {
  const app = load({ fetchImpl: imageBackend(() => ({ status: 503, body: { success: false, error: "MODEL_UNAVAILABLE", message: "Ollama no responde" } })) });
  await tick(); await tick();

  await drawWith(app, "un sol");

  assert.match(dom(app, "result").textContent, /El modelo local no está disponible.*Ollama no responde/);
  assert.equal(dom(app, "image-draw").disabled, false, "se puede reintentar");
});

test("mientras dibuja muestra reloj, la espera honesta y Cancelar, y bloquea lo demás que usa el modelo", async () => {
  let release;
  const gate = new Promise((r) => { release = r; });
  const base = imageBackend(() => drawing());
  const app = load({ fetchImpl: async (u, o) => { if (String(u).includes("/images/jobs")) await gate; return base(u, o); } });
  await tick(); await tick();

  dom(app, "image-text").value = "un sol";
  const pending = dom(app, "image-draw").onclick();
  await tick();

  assert.match(dom(app, "result").textContent, /00:00/);
  assert.match(dom(app, "result").textContent, /entre 1 y 2 minutos/);
  assert.equal(dom(app, "image-cancel").hidden, false);
  assert.equal(dom(app, "result").getAttribute("aria-busy"), "true");
  for (const id of ["image-draw", "send", "receipt-read", "rec"]) assert.equal(dom(app, id).disabled, true, id + " queda bloqueado");

  release(); await pending; await tick();
  assert.equal(dom(app, "image-cancel").hidden, true);
  assert.equal(dom(app, "image-draw").disabled, false);
  assert.equal(dom(app, "send").disabled, false);
  assert.equal(dom(app, "receipt-read").disabled, false);
});

test("cancelar aborta la petición y avisa de que el modelo seguirá ocupado hasta terminar", async () => {
  const base = imageBackend(() => drawing());
  const app = load({ fetchImpl: (u, o) => String(u).includes("/images/jobs")
    ? new Promise((_, reject) => o.signal.addEventListener("abort", () => { const e = new Error("abort"); e.name = "AbortError"; reject(e); }))
    : base(u, o) });
  await tick(); await tick();

  dom(app, "image-text").value = "un sol";
  const pending = dom(app, "image-draw").onclick();
  await tick();
  dom(app, "image-cancel").onclick();
  await pending; await tick();

  assert.match(dom(app, "result").textContent, /Cancelado.*seguirá ocupado/);
  assert.equal(dom(app, "image-draw").disabled, false);
  assert.equal(dom(app, "image-cancel").hidden, true);
});

test("al terminar el resultado se lleva a la vista y recibe el foco, también con un error", async () => {
  const app = load({ fetchImpl: imageBackend(() => drawing()) });
  await tick(); await tick();
  await drawWith(app, "un sol");
  assert.ok(dom(app, "result").__scrolled);
  assert.equal(dom(app, "result").__focused, true);

  const mal = load({ fetchImpl: imageBackend(() => ({ status: 503, body: { success: false, error: "MODEL_UNAVAILABLE", message: "x" } })) });
  await tick(); await tick();
  await drawWith(mal, "un sol");
  assert.ok(dom(mal, "result").__scrolled);
});

test("los tres ejemplos cargan una descripción sobre el tema de la charla y de la tienda", async () => {
  const app = load({ fetchImpl: imageBackend(() => drawing()) });
  await tick(); await tick();

  dom(app, "image-ex1").onclick();
  assert.match(dom(app, "image-text").value, /Andes de Ayacucho.*laptop/);
  dom(app, "image-ex2").onclick();
  assert.match(dom(app, "image-text").value, /estante con cajas de productos.*stock/);
  dom(app, "image-ex3").onclick();
  assert.match(dom(app, "image-text").value, /laptop.*Wi-Fi tachado.*sin internet/);
  for (const id of ["image-ex1", "image-ex2", "image-ex3"]) assert.ok(dom(app, id), id);
});

// ---------- una sola pantalla de resultado para las tres tareas: pestañas + pasos con tokens ----------
const TABS = ["ask", "receipt", "image", "background"];
const shown = (app) => TABS.filter((t) => !dom(app, "panel-" + t).hidden);
const selected = (app) => TABS.filter((t) => dom(app, "tab-" + t).getAttribute("aria-selected") === "true");
const stepTitles = (app) => all(dom(app, "result")).filter((n) => n.tagName === "h3").map((n) => n.textContent);
const key = (app, tab, k) => { let prevented = false; dom(app, "tab-" + tab).listeners.keydown.forEach((f) => f({ key: k, preventDefault() { prevented = true; } })); return prevented; };

test("las pestañas muestran una sola tarea a la vez y marcan cuál está elegida", async () => {
  const app = load();
  await tick();

  for (const t of TABS) {
    dom(app, "tab-" + t).onclick();
    assert.deepEqual(shown(app), [t], "solo el panel de " + t);
    assert.deepEqual(selected(app), [t]);
    for (const o of TABS) assert.equal(dom(app, "tab-" + o).tabIndex, o === t ? 0 : -1, "solo la pestaña activa entra en el orden de tabulación");
  }
});

test("cada pestaña conserva su resultado sin mostrarlo en otra tarea", async () => {
  const app = load({ fetchImpl: backend(() => reply({}, [])) });
  await tick();
  await ask(app, "una pregunta");
  const original = dom(app, "result").children[0];
  dom(app, "tab-background").onclick();
  assert.equal(dom(app, "result").children.length, 0, "no aparece la respuesta del chat en Quitar fondo");
  assert.equal(dom(app, "model-options").hidden, true, "Gemma no es una opción del recorte");
  dom(app, "tab-ask").onclick();
  assert.equal(dom(app, "result").children[0], original, "se conserva la respuesta al volver");
  assert.equal(dom(app, "model-options").hidden, false);
});

test("seleccionar una foto muestra la vista previa y habilita el recorte; un archivo inválido lo deshabilita", async () => {
  const app = load();
  await tick();
  assert.equal(dom(app, "background-remove").disabled, true);
  dom(app, "background-file").files = [{ name: "producto.png", type: "image/png", size: 1024 }];
  await dom(app, "background-file").onchange();
  assert.equal(dom(app, "background-preview").hidden, false);
  assert.match(dom(app, "background-selection").textContent, /producto.png/);
  assert.equal(dom(app, "background-remove").disabled, false);
  dom(app, "background-file").files = [{ name: "documento.svg", type: "image/svg+xml", size: 1024 }];
  await dom(app, "background-file").onchange();
  assert.equal(dom(app, "background-preview").hidden, true);
  assert.equal(dom(app, "background-remove").disabled, true);
});

test("una tarea en curso impide cambiar a otra pestaña y recupera las opciones al terminar", async () => {
  let release;
  const app = load({ fetchImpl: async (url) => {
    if (String(url).includes("/query")) return new Promise((resolve) => { release = () => resolve(json(reply({}, []))); });
    return json({ status: "READY", content: [] });
  } });
  await tick();
  dom(app, "msg").value = "consulta lenta";
  const pending = dom(app, "send").onclick();
  assert.equal(dom(app, "tab-background").disabled, true);
  dom(app, "tab-background").onclick();
  assert.deepEqual(selected(app), ["ask"]);
  release(); await pending;
  assert.equal(dom(app, "tab-background").disabled, false);
  dom(app, "tab-background").onclick();
  assert.deepEqual(selected(app), ["background"]);
});

test("las flechas, Inicio y Fin cambian de pestaña y llevan el foco; otra tecla no hace nada", async () => {
  const app = load();
  await tick();

  assert.equal(key(app, "ask", "ArrowRight"), true);
  assert.deepEqual(shown(app), ["receipt"]);
  assert.equal(dom(app, "tab-receipt").__focused, true);
  key(app, "receipt", "ArrowRight");
  assert.deepEqual(shown(app), ["image"]);
  key(app, "image", "ArrowRight");
  assert.deepEqual(shown(app), ["background"]);
  key(app, "background", "ArrowRight");
  assert.deepEqual(shown(app), ["ask"], "da la vuelta al final");
  key(app, "ask", "ArrowLeft");
  assert.deepEqual(shown(app), ["background"], "y al principio");
  key(app, "image", "Home");
  assert.deepEqual(shown(app), ["ask"]);
  key(app, "ask", "End");
  assert.deepEqual(shown(app), ["background"]);
  assert.equal(key(app, "background", "a"), false, "las demás teclas siguen funcionando con normalidad");
  assert.deepEqual(shown(app), ["background"]);
});

test("la boleta se muestra con los mismos pasos que una pregunta: lectura, verificación, resultado y consumo", async () => {
  const app = load({ fetchImpl: receiptBackend(() => receipt()) });
  await tick(); await tick();

  await readReceiptWith(app, "2 Teclado Logitech 180.00");

  assert.deepEqual(stepTitles(app), ["Lectura", "Verificación", "Resultado", "Consumo"]);
  const text = dom(app, "result").textContent;
  assert.match(text, /Dónde se fue el tiempo · 9\.5 s/);
  assert.match(text, /Modelo9\.3 s/, "el tramo del modelo");
  assert.match(text, /Verificar12 ms/, "y el del servidor, en milisegundos");
  assert.match(text, /952 tokens · entrada 812 · salida 140/);
  assert.match(text, /Leer boleta · “2 Teclado Logitech 180.00”/);
});

test("el dibujo se muestra con los mismos pasos: dibujo, reconstrucción, resultado y consumo", async () => {
  const app = load({ fetchImpl: imageBackend(() => drawing()) });
  await tick(); await tick();

  await drawWith(app, "un sol naranja");

  assert.deepEqual(stepTitles(app), ["Dibujo", "Reconstrucción", "Resultado", "Consumo"]);
  const text = dom(app, "result").textContent;
  assert.match(text, /Reconstruir SVG4 ms/);
  assert.match(text, /850 tokens · entrada 150 · salida 700/);
  assert.match(text, /Crear imagen · “un sol naranja”/);
  assert.match(text, /No se quitó nada/);
});

test("en el resultado de boleta y dibujo la respuesta lleva la clase que la sube primero en el teléfono", async () => {
  const app = load({ fetchImpl: receiptBackend(() => receipt()) });
  await tick(); await tick();
  await readReceiptWith(app, "x");
  assert.equal(all(dom(app, "result")).filter((n) => n.className === "respuesta").length, 1);

  const app2 = load({ fetchImpl: imageBackend(() => drawing()) });
  await tick(); await tick();
  await drawWith(app2, "un sol");
  assert.equal(all(dom(app2, "result")).filter((n) => n.className === "respuesta").length, 1);
});

test("sin tokens del modelo la boleta y el dibujo lo dicen en lugar de mostrar ceros", async () => {
  const app = load({ fetchImpl: receiptBackend(() => receipt({ tokens: null, stages: undefined })) });
  await tick(); await tick();

  await readReceiptWith(app, "x");

  assert.match(dom(app, "result").textContent, /sin cifras del modelo/);
  assert.doesNotMatch(dom(app, "result").textContent, /0 tokens/);
});

test("los tokens de la boleta y del dibujo se suman al consumo de la sesión junto con los de las preguntas", async () => {
  const fetchImpl = async (url, opts) => {
    url = String(url);
    if (url.includes("/receipts/read")) return json(receipt());
    if (url.includes("/images/jobs")) return imageBackend(() => drawing())(url, opts);
    return backend(() => ({ ...reply({}, []), tokens: { prompt: 100, completion: 20, total: 120 } }))(url, opts);
  };
  const app = load({ fetchImpl });
  await tick(); await tick();

  await ask(app, "una pregunta");
  await readReceiptWith(app, "x");
  await drawWith(app, "un sol");

  assert.match(dom(app, "result").textContent, /3 consultas · 1\D?922 tokens/, "120 + 952 + 850");
});

test("mientras la boleta se lee, preguntar y dibujar quedan bloqueados, y se liberan al terminar", async () => {
  let release;
  const app = load({ fetchImpl: async (url, opts) => String(url).includes("/receipts/read")
    ? new Promise((r) => { release = () => r(json(receipt())); }) : backend(() => reply({}, []))(url, opts) });
  await tick(); await tick();

  dom(app, "receipt-text").value = "x";
  const pending = dom(app, "receipt-read").onclick();
  await tick();
  for (const id of ["send", "receipt-read", "image-draw"]) assert.equal(dom(app, id).disabled, true, id + " bloqueado");

  release(); await pending; await tick();
  for (const id of ["send", "receipt-read", "image-draw"]) assert.equal(dom(app, id).disabled, false, id + " libre");
});

// ---------- ronda 2: el aviso de "ocupado" tras cancelar un dibujo ----------
async function cancelDrawingThenAsk(app, msAfter) {
  dom(app, "image-text").value = "un sol";
  const pending = dom(app, "image-draw").onclick();
  await tick();
  dom(app, "image-cancel").onclick();
  await pending; await tick();
  app.perf.t += msAfter;
  dom(app, "msg").value = "pregunta";
  await dom(app, "send").onclick();
  await tick();
  return all(dom(app, "result")).find((n) => n.className === "hint");
}
const busyAfterDrawing = () => {
  const base = backend(() => reply({}, []));
  return async (u, o) => {
    u = String(u);
    if (u.includes("/images/jobs")) return new Promise((_, reject) => o.signal.addEventListener("abort", () => { const e = new Error("abort"); e.name = "AbortError"; reject(e); }));
    if (u.includes("/agent/query")) return json({ success: false, error: "MODEL_BUSY", message: "El modelo local está ocupado con otra consulta. Reintenta en unos segundos." }, 429);
    return base(u, o);
  };
};

test("tras cancelar un dibujo, el aviso de modelo ocupado dice cuánto hace y que puede tardar hasta 2 minutos", async () => {
  const app = load({ fetchImpl: busyAfterDrawing() });
  await tick(); await tick();

  const hint = await cancelDrawingThenAsk(app, 12000);

  assert.match(hint.textContent, /Cancelaste un dibujo hace 12 s/);
  assert.match(hint.textContent, /hasta 2 minutos/);
  assert.doesNotMatch(hint.textContent, /unos segundos/, "no promete algo que no es verdad");
});

test("pasado el tiempo máximo del dibujo vuelve el aviso normal, y sin haber cancelado nada nunca sale el de dibujo", async () => {
  const tarde = load({ fetchImpl: busyAfterDrawing() });
  await tick(); await tick();
  const hintTarde = await cancelDrawingThenAsk(tarde, 200000);
  assert.match(hintTarde.textContent, /Reintenta en unos segundos/);
  assert.doesNotMatch(hintTarde.textContent, /Cancelaste/);

  const sinCancelar = load({ fetchImpl: busyAfterDrawing() });
  await tick(); await tick();
  dom(sinCancelar, "msg").value = "pregunta";
  await dom(sinCancelar, "send").onclick();
  await tick();
  const hint = all(dom(sinCancelar, "result")).find((n) => n.className === "hint");
  assert.match(hint.textContent, /Reintenta en unos segundos/);
});

// ---------- ronda móvil: la respuesta va primero en un teléfono ----------
test("el paso Respuesta lleva la clase que permite ponerlo primero en un teléfono, con y sin el paso Efecto", async () => {
  const lectura = load({ fetchImpl: backend(() => reply({ getProductByName: [{ name: "Teclado Logitech" }] }, ["getProductByName"])) });
  await tick(); await tick();
  await ask(lectura);
  const pasosLectura = all(dom(lectura, "result")).filter((n) => n.tagName === "li" && n.className === "respuesta");
  assert.equal(pasosLectura.length, 1, "exactamente un paso es la respuesta");
  assert.match(pasosLectura[0].textContent, /Respuesta/);

  const data = { createRestockOrder: { id: 3, items: [{ productName: "Webcam HD", requestedQuantity: 16 }], skipped: [] } };
  const escritura = load({ fetchImpl: backend(() => timed(data, ["createRestockOrder"], [{ tool: "createRestockOrder", atMs: 900, failed: false }], 1500)) });
  await tick(); await tick();
  await ask(escritura);
  const pasosEscritura = all(dom(escritura, "result")).filter((n) => n.tagName === "li" && n.className === "respuesta");
  assert.equal(pasosEscritura.length, 1);
  assert.match(pasosEscritura[0].textContent, /Respuesta/);
});

test("solo la respuesta lleva esa clase: Decisión, Datos, Efecto y Consumo no", async () => {
  const data = { createRestockOrder: { id: 3, items: [{ productName: "Webcam HD", requestedQuantity: 16 }], skipped: [] } };
  const app = load({ fetchImpl: backend(() => timed(data, ["createRestockOrder"], [{ tool: "createRestockOrder", atMs: 900, failed: false }], 1500)) });
  await tick(); await tick();

  await ask(app);

  const pasos = all(dom(app, "result")).filter((n) => n.tagName === "li" && n.children.some((c) => c.tagName === "div" && c.className === "tr-h"));
  const conClase = pasos.filter((n) => n.className === "respuesta").map((n) => n.textContent.slice(0, 12));
  assert.equal(conClase.length, 1, "pasos: " + pasos.map((n) => n.textContent.slice(0, 10)).join(" | "));
  assert.match(conClase[0], /Respuesta/);
});

// ---------- avance en directo (SSE) y dibujos en segundo plano ----------
const enc = new TextEncoder();
/** Respuesta de flujo SSE que el test alimenta a mano: push() entrega un trozo, end() cierra. */
function sseResponse() {
  const waiting = []; const queue = []; let closed = false;
  const deliver = () => { while (waiting.length && (queue.length || closed)) waiting.shift()(queue.length ? { value: queue.shift(), done: false } : { value: undefined, done: true }); };
  return {
    ok: true, status: 200, headers: { get: (h) => (h.toLowerCase() === "content-type" ? "text/event-stream;charset=UTF-8" : null) },
    body: { getReader: () => ({ read: () => new Promise((r) => { waiting.push(r); deliver(); }) }) },
    push(text) { queue.push(enc.encode(text)); deliver(); }, end() { closed = true; deliver(); }
  };
}
const ev = (name, data) => "event:" + name + "\ndata:" + JSON.stringify(data) + "\n\n";
const waitText = (app) => all(app.byId.get("result")).find((n) => n.className === "wait-txt").textContent;
/** Carga la página con /query/stream servido por `stream`; lo demás, como siempre. */
function loadStreaming(stream) {
  const base = backend(() => reply({}, []));
  return load({ fetchImpl: async (u, o) => String(u).includes("/query/stream") ? stream : base(u, o) });
}

test("la pregunta muestra cada herramienta que termina mientras el modelo sigue trabajando, y al final la respuesta", async () => {
  const stream = sseResponse();
  const app = loadStreaming(stream);
  await tick(); await tick();

  app.byId.get("msg").value = "reponer";
  const pending = app.byId.get("send").onclick();
  await tick();
  stream.push(ev("progress", { phase: "MODEL", detail: null, failed: false, atMs: 0 }));
  await tick();
  assert.match(waitText(app), /decidiendo qué herramienta/);

  stream.push(ev("progress", { phase: "TOOL", detail: "getLowStockProducts", failed: false, atMs: 4200 }));
  await tick();
  const live = all(app.byId.get("result")).filter((n) => n.tagName === "li" && /getLowStockProducts/.test(n.textContent));
  assert.equal(live.length, 1);
  assert.match(live[0].textContent, /✓ getLowStockProducts\(\) · 4\.2 s/);
  assert.match(waitText(app), /redactando la respuesta/);
  assert.equal(app.byId.get("send").disabled, true, "todavía no terminó");

  stream.push(ev("result", { ...reply({ getLowStockProducts: [] }, ["getLowStockProducts"]), message: "Listo" }));
  stream.end();
  await pending; await tick();
  assert.match(app.byId.get("result").textContent, /Listo/);
  assert.equal(app.byId.get("send").disabled, false);
});

test("una herramienta que falla se ve como fallida en el avance", async () => {
  const stream = sseResponse();
  const app = loadStreaming(stream);
  await tick(); await tick();
  app.byId.get("msg").value = "reponer";
  const pending = app.byId.get("send").onclick();
  await tick();

  stream.push(ev("progress", { phase: "TOOL", detail: "createRestockOrder", failed: true, atMs: 900 }));
  await tick();

  const li = all(app.byId.get("result")).find((n) => n.tagName === "li" && /createRestockOrder/.test(n.textContent));
  assert.match(li.textContent, /✗ createRestockOrder\(\) falló/);
  assert.equal(li.className, "fail");
  stream.end(); await pending;
});

test("un evento partido entre dos trozos de red se junta antes de leerlo", async () => {
  const stream = sseResponse();
  const app = loadStreaming(stream);
  await tick(); await tick();
  app.byId.get("msg").value = "hola";
  const pending = app.byId.get("send").onclick();
  await tick();

  const whole = ev("result", { ...reply({}, []), message: "partido" });
  stream.push(whole.slice(0, 25)); await tick();
  stream.push(whole.slice(25)); stream.end();
  await pending; await tick();

  assert.match(app.byId.get("result").textContent, /partido/);
});

test("un error dentro del flujo se muestra igual que un error normal (modelo ocupado)", async () => {
  const stream = sseResponse();
  const app = loadStreaming(stream);
  await tick(); await tick();
  app.byId.get("msg").value = "hola";
  const pending = app.byId.get("send").onclick();
  await tick();

  stream.push(ev("error", { status: 429, body: { success: false, error: "MODEL_BUSY", message: "ocupado" } }));
  stream.end();
  await pending; await tick();

  assert.match(app.byId.get("result").textContent, /El modelo está ocupado/);
  assert.equal(app.byId.get("send").disabled, false);
});

test("si el flujo se corta sin resultado se dice que no se pudo contactar, no se queda esperando", async () => {
  const stream = sseResponse();
  const app = loadStreaming(stream);
  await tick(); await tick();
  app.byId.get("msg").value = "hola";
  const pending = app.byId.get("send").onclick();
  await tick();

  stream.push(ev("progress", { phase: "MODEL", detail: null, failed: false, atMs: 0 }));
  stream.end();
  await pending; await tick();

  assert.match(app.byId.get("result").textContent, /No se pudo contactar/);
  assert.equal(app.byId.get("send").disabled, false);
});

test("un 400 antes de abrir el flujo sigue mostrándose como error de validación", async () => {
  const base = backend(() => reply({}, []));
  const app = load({ fetchImpl: async (u, o) => String(u).includes("/query/stream")
    ? json({ success: false, error: "VALIDATION_ERROR", message: "message: no puede estar vacío" }, 400) : base(u, o) });
  await tick(); await tick();
  app.byId.get("msg").value = "hola";

  await app.byId.get("send").onclick(); await tick();

  assert.match(app.byId.get("result").textContent, /Revisa la consulta/);
});

test("el dibujo se pide como trabajo y se pregunta cada 2 s hasta que termina, sin dejar una petición abierta", async () => {
  let polls = 0;
  const app = load({ fetchImpl: async (u, o) => {
    u = String(u);
    if (u.endsWith("/images/jobs")) return json({ id: "j9", status: "RUNNING", elapsedMs: 0 }, 202);
    if (u.endsWith("/images/jobs/j9")) { polls += 1; return json(polls < 3 ? { id: "j9", status: "RUNNING", elapsedMs: polls * 2000 } : { id: "j9", status: "DONE", elapsedMs: 6000, image: drawing() }); }
    return backend(() => reply({}, []))(u, o);
  } });
  await tick(); await tick();

  dom(app, "image-text").value = "un sol";
  const pending = dom(app, "image-draw").onclick();
  for (let i = 0; i < 6; i++) { await tick(); app.timeoutFns.splice(0).forEach((f) => f()); }
  await pending; await tick();

  assert.equal(polls, 3, "dos veces RUNNING y la tercera DONE");
  assert.ok(app.timeouts.filter((ms) => ms === 2000).length >= 2, "esperó 2 s entre consultas: " + app.timeouts);
  assert.ok(imgOf(app), "el dibujo se muestra");
});

test("un trabajo que termina FAILED muestra el mismo error que antes, con su causa", async () => {
  const app = load({ fetchImpl: async (u, o) => {
    u = String(u);
    if (u.endsWith("/images/jobs")) return json({ id: "j9", status: "RUNNING", elapsedMs: 0 }, 202);
    if (u.endsWith("/images/jobs/j9")) return json({ id: "j9", status: "FAILED", elapsedMs: 3, error: { status: 429, body: { success: false, error: "MODEL_BUSY", message: "ocupado" } } });
    return backend(() => reply({}, []))(u, o);
  } });
  await tick(); await tick();

  await drawWith(app, "un sol");

  assert.match(dom(app, "result").textContent, /El modelo está ocupado/);
  assert.equal(dom(app, "image-draw").disabled, false);
});

test("cancelar un dibujo avisa al servidor con el id del trabajo para que descarte el resultado", async () => {
  const calls = [];
  const app = load({ fetchImpl: async (u, o) => {
    u = String(u); calls.push(((o && o.method) || "GET") + " " + u);
    if (u.endsWith("/images/jobs")) return json({ id: "j9", status: "RUNNING", elapsedMs: 0 }, 202);
    if (u.endsWith("/images/jobs/j9") && (!o || !o.method)) return json({ id: "j9", status: "RUNNING", elapsedMs: 1 });
    if (u.endsWith("/images/jobs/j9") && o.method === "DELETE") return { ok: true, status: 204, json: async () => null };
    return backend(() => reply({}, []))(u, o);
  } });
  await tick(); await tick();

  dom(app, "image-text").value = "un sol";
  const pending = dom(app, "image-draw").onclick();
  await tick(); await tick();
  dom(app, "image-cancel").onclick();
  await pending; await tick();

  assert.ok(calls.includes("DELETE /api/images/jobs/j9"), calls.join(" | "));
  assert.match(dom(app, "result").textContent, /Cancelado.*seguirá ocupado/);
  assert.equal(dom(app, "image-draw").disabled, false);
});

// ---------- galería: dibujos ya hechos por el modelo, al instante ----------
const GALLERY = [{ prompt: "Los Andes de Ayacucho al atardecer con una laptop pequeña en primer plano", ...drawing({ executionTimeMs: 63962, stages: [{ name: "Modelo", ms: 63930 }, { name: "Reconstruir SVG", ms: 31 }] }) }];

/** Backend con galería y con el dibujo en vivo; `sent` recuerda las peticiones de dibujo que llegaron al modelo. */
function galleryBackend(sent, gallery = GALLERY) {
  const live = imageBackend(() => drawing(), sent);
  return async (u, o) => String(u).includes("gallery.json") ? (gallery ? json(gallery) : json({ message: "no existe" }, 404)) : live(u, o);
}

test("una descripción igual a un ejemplo se muestra al instante, sin llamar al modelo, y dice que es un dibujo guardado", async () => {
  const sent = [];
  const app = load({ fetchImpl: galleryBackend(sent) });
  await tick(); await tick();

  dom(app, "image-ex1").onclick();
  await dom(app, "image-draw").onclick();
  await tick();

  assert.equal(sent.length, 0, "no se pidió ningún dibujo al servidor");
  assert.ok(imgOf(app), "el dibujo se muestra");
  const text = dom(app, "result").textContent;
  assert.match(text, /Dibujo guardado: Gemma lo hizo en 64 s antes de la charla/);
  assert.match(text, /Dónde se fue el tiempo · 64 s \(cuando se generó\)/);
  assert.match(text, /Son los tokens de cuando Gemma hizo este dibujo; ahora no se usó el modelo/);
  assert.equal(dom(app, "image-draw").disabled, false, "no ocupó el modelo");
  assert.equal(dom(app, "send").disabled, false);
});

test("un dibujo guardado no suma tokens al consumo de la sesión", async () => {
  const app = load({ fetchImpl: galleryBackend([]) });
  await tick(); await tick();

  dom(app, "image-ex1").onclick();
  await dom(app, "image-draw").onclick();
  await tick();

  assert.match(dom(app, "result").textContent, /sin consultas con tokens todavía/);
});

test("Generar de nuevo con el modelo sí pide el dibujo al servidor", async () => {
  const sent = [];
  const app = load({ fetchImpl: galleryBackend(sent) });
  await tick(); await tick();
  dom(app, "image-ex1").onclick();
  await dom(app, "image-draw").onclick();
  await tick();

  const again = all(dom(app, "result")).find((n) => n.tagName === "button" && /Generar de nuevo/.test(n.textContent));
  assert.ok(again, "hay un botón para volver a generarlo");
  await again.onclick();
  await tick();

  assert.equal(sent.length, 1, "ahora sí se pidió al modelo");
  assert.doesNotMatch(dom(app, "result").textContent, /Dibujo guardado/);
  assert.match(dom(app, "result").textContent, /Dónde se fue el tiempo · 54 s(?! \(cuando)/, "el resultado es del modelo, no de la galería");
});

test("una descripción que no está en la galería se dibuja con el modelo como siempre", async () => {
  const sent = [];
  const app = load({ fetchImpl: galleryBackend(sent) });
  await tick(); await tick();

  await drawWith(app, "un gato naranja");

  assert.equal(sent.length, 1);
  assert.doesNotMatch(dom(app, "result").textContent, /Dibujo guardado/);
});

test("sin galería (404) todo funciona como antes y el ejemplo se dibuja con el modelo", async () => {
  const sent = [];
  const app = load({ fetchImpl: galleryBackend(sent, null) });
  await tick(); await tick();

  dom(app, "image-ex1").onclick();
  await dom(app, "image-draw").onclick();
  await tick();

  assert.equal(sent.length, 1);
});

test("un icono usa el modelo y envía su estilo aunque la descripción exista en la galería", async () => {
  const sent = [];
  const example = { prompt: "una laptop", svg: "<svg/>", model: "m", executionTimeMs: 1000, removed: 0 };
  const app = load({ fetchImpl: async (url, opts) => {
    if (url === "gallery.json") return json([example]);
    if (url === "/api/images/jobs") { sent.push(JSON.parse(opts.body)); return json({ id: "job" }); }
    if (url === "/api/images/jobs/job") return json({ status: "DONE", image: drawing() });
    return json({ status: "READY", content: [] });
  } });
  await tick(); await tick();
  dom(app, "image-style").value = "ICON";
  await drawWith(app, "una laptop");
  assert.equal(sent[0].style, "ICON");
  assert.doesNotMatch(dom(app, "result").textContent, /Dibujo guardado/);
});
