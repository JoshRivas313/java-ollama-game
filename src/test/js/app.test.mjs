// Pruebas de la lógica de app.js sin navegador ni dependencias: Node ejecuta el script real contra un DOM mínimo.
// Ejecutar: node --test src/test/js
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
    this.style = { setProperty() {} }; this.className = ""; this._text = ""; this.hidden = false;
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
  focus() {} scrollIntoView() {} click() {}
}

/** Carga app.js en un contexto aislado. `fetchImpl` simula el backend; devuelve lo necesario para inspeccionar. */
function load({ protocol = "http:", fetchImpl = async () => json({ status: "READY", model: "gemma4:e4b", detail: "ok" }), onLine = true } = {}) {
  const byId = new Map();
  const documentListeners = {};
  const fetched = [];
  const timeouts = [];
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
    document, location: { protocol }, navigator: { onLine },
    window: { addEventListener() {} }, localStorage: { getItem: () => null, setItem() {} },
    matchMedia: () => ({ matches: false }), performance: { now: () => 0 },
    fetch: async (url, opts) => { fetched.push(String(url)); return fetchImpl(url, opts); },
    setInterval: () => 0, clearTimeout: () => {}, setTimeout: (fn, ms) => { timeouts.push(ms); return timeouts.length; },
    Intl, Date, console, AbortController, Promise, Map, Set, JSON, Object, String, Number, Boolean, Math, Array, Error,
  });
  vm.runInContext(APP_JS, ctx);
  return { byId, fetched, timeouts, documentListeners, document };
}

function json(body, status = 200) {
  return { ok: status < 400, status, json: async () => body };
}
const tick = () => new Promise((r) => setImmediate(r));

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
