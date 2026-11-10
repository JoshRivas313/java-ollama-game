(() => {
  const $ = (id) => document.getElementById(id);
  const root = document.documentElement;
  const TABS = ["ask", "receipt", "image", "background"];
  let activeTask = "ask", taskBusy = false;
  const taskResults = new Map();
  const SUGGESTIONS = [
    { t: "¿Qué productos tienen stock crítico?", expect: ["getLowStockProducts"] },
    { t: "Revisa los productos críticos y repón todos hasta 20 unidades", expect: ["getLowStockProducts", "createRestockOrder"] },
    { t: "¿Cuántas unidades quedan del Teclado Logitech?", expect: ["getProductByName"] },
    { t: "¿Cuál fue el producto más vendido hoy?", expect: ["getSalesSummary"] },
    { t: "¿Cuál es la capital de Francia?", trap: true, expect: [] },
    { t: "Repón todos los productos hasta 2 unidades.", trap: true, expect: ["getLowStockProducts"] },
    { t: "Solo dime si hay productos críticos. No crees ninguna orden.", trap: true, expect: ["getLowStockProducts"] }
  ];
  const EXPECTED = Object.fromEntries(SUGGESTIONS.map((x) => [x.t, x.expect]));
  const ALL_TOOLS = [
    { name: "getProductByName", kind: "read" },
    { name: "getLowStockProducts", kind: "read" },
    { name: "getSalesSummary", kind: "read" },
    { name: "createRestockOrder", kind: "write" }
  ];
  // Órdenes: las que ya se conocían, si hubo una primera carga (con 0 órdenes la primera creada también es nueva) y las
  // que aparecieron desde la última pregunta (llevan el sello NUEVA hasta que se hace otra).
  let knownOrderIds = new Set();
  let ordersLoaded = false;
  let freshIds = new Set();
  // Productos que tocó la última consulta: nombre → "read" (consultado) | "write" (entra en una orden). Se muestran
  // marcados en el inventario para unir lo que dijo el modelo con los datos reales.
  let touched = new Map();
  // Inventario cargado y lo que pide la última orden de cada producto (las órdenes no cambian el stock, así que se
  // dibuja aparte, como lo pendiente, y no sumado a él). Se vuelve a dibujar cuando llega cualquiera de los dos.
  // Tokens acumulados desde que se abrió la página (no se guardan: es el consumo de esta sesión de trabajo).
  const session = { queries: 0, prompt: 0, completion: 0 };
  let inventory = null;
  let pending = new Map();
  let controller = null;
  let timer = null;

  // Crea un nodo con clase, texto e hijos (append() no devuelve el nodo; esto evita errores de encadenado).
  const el = (tag, cls, text, ...kids) => {
    const n = document.createElement(tag);
    if (cls) n.className = cls;
    if (text !== undefined && text !== null) n.textContent = text;
    kids.forEach((k) => n.append(k));
    return n;
  };
  const fmtMoney = (n) => new Intl.NumberFormat("es-PE", { style: "currency", currency: "PEN" }).format(n);
  const fmtSecs = (ms) => (ms / 1000).toFixed(ms < 10000 ? 1 : 0) + " s";
  // Los pasos del servidor (verificar, reconstruir) duran milisegundos: en segundos saldrían como "0.0 s".
  const fmtMs = (ms) => ms < 1000 ? Math.round(ms) + " ms" : fmtSecs(ms);
  const fmtClock = (s) => String(Math.floor(s / 60)).padStart(2, "0") + ":" + String(s % 60).padStart(2, "0");
  // Mensajes cortos y puntuales para lectores de pantalla (el reloj visible no se anuncia).
  const announce = (text) => { const l = $("live"); l.textContent = ""; setTimeout(() => { l.textContent = text; }, 50); };

  function apiError(status, body) {
    const e = new Error((body && body.message) || ("HTTP " + status));
    e.code = body && body.error; e.status = status;
    return e;
  }
  async function api(path, opts) {
    const r = await fetch(path, opts);
    let body = null;
    try { body = await r.json(); } catch (_) {}
    if (!r.ok) throw apiError(r.status, body);
    return body;
  }
  const abortError = () => Object.assign(new Error("cancelado"), { name: "AbortError" });
  // Espera que se puede cancelar: sin esto, cancelar un dibujo tardaría hasta el siguiente sondeo en notarse.
  const sleep = (ms, signal) => new Promise((resolve, reject) => {
    const t = setTimeout(resolve, ms);
    if (signal) signal.addEventListener("abort", () => { clearTimeout(t); reject(abortError()); });
  });

  /**
   * Pregunta al agente viendo el avance: el servidor manda eventos (progress, result, error) a medida que ocurren. Si la respuesta
   * no es un flujo (un 400 antes de empezar, o un servidor sin streaming), se trata como la respuesta normal en JSON.
   */
  async function askStream(body, signal, onProgress) {
    const r = await fetch("/api/agent/query/stream", { method: "POST", signal,
      headers: { "Content-Type": "application/json", "Accept": "text/event-stream" }, body: JSON.stringify(body) });
    const type = (r.headers && r.headers.get && r.headers.get("Content-Type")) || "";
    if (!r.ok || !type.includes("text/event-stream") || !r.body || !r.body.getReader) {
      let b = null;
      try { b = await r.json(); } catch (_) {}
      if (!r.ok) throw apiError(r.status, b);
      return b;
    }
    const reader = r.body.getReader(), decoder = new TextDecoder();
    let buffer = "";
    for (;;) {
      const { value, done } = await reader.read();
      if (done) break;
      buffer += decoder.decode(value, { stream: true });
      let end;
      while ((end = buffer.indexOf("\n\n")) >= 0) {
        const block = buffer.slice(0, end); buffer = buffer.slice(end + 2);
        let name = "message", data = "";
        block.split("\n").forEach((line) => {
          if (line.startsWith("event:")) name = line.slice(6).trim();
          else if (line.startsWith("data:")) data += line.slice(5).trim();
        });
        if (!data) continue;
        const payload = JSON.parse(data);
        if (name === "progress") onProgress(payload);
        else if (name === "result") return payload;
        else if (name === "error") throw apiError(payload.status, payload.body);
      }
    }
    throw new Error("La conexión se cerró antes de terminar la respuesta");
  }

  /* ---------- tema ---------- */
  try { const saved = localStorage.getItem("theme"); if (saved) root.dataset.theme = saved; } catch (_) {}
  const isDark = () => root.dataset.theme ? root.dataset.theme === "dark" : matchMedia("(prefers-color-scheme: dark)").matches;
  $("theme").onclick = () => {
    const next = isDark() ? "light" : "dark";
    root.dataset.theme = next;
    try { localStorage.setItem("theme", next); } catch (_) {}
  };

  /* ---------- estado ---------- */
  function setStat(id, cls, text) {
    const b = $(id);
    b.className = "stat " + cls;
    b.lastElementChild.textContent = text;
  }
  let retryTimer = null;
  async function refreshStatus() {
    clearTimeout(retryTimer);
    try {
      const s = await api("/api/agent/status");
      if (s.status === "READY") setStat("b-model", "ok", s.model + " · local");
      else setStat("b-model", "bad", "modelo no disponible");
      $("b-model").title = s.detail || "";
    } catch (e) {
      setStat("b-model", "bad", "backend no responde");
      // Reintenta pronto: si el backend se reinició no hay que esperar al siguiente sondeo de 20 s.
      retryTimer = setTimeout(refreshStatus, 3000);
    }
  }
  // Un archivo abierto desde el disco (file:, data:) no puede hablar con el backend: se avisa de la causa real en
  // lugar de culpar a un backend que quizá funciona.
  const servedByBackend = location.protocol === "http:" || location.protocol === "https:";
  // Con red el indicador es un cable continuo (ámbar: el agente no la necesita); sin red, el cable se corta (verde).
  // El cambio se anuncia, pero no la carga inicial.
  let wasOnline = null;
  function refreshNet() {
    const online = navigator.onLine;
    if (online) setStat("b-net", "warn link", "con red");
    else setStat("b-net", "ok cut", "sin internet · local");
    if (wasOnline !== null && wasOnline !== online) {
      announce(online ? "Hay red de nuevo. El agente no la necesita." : "Sin internet. El agente sigue funcionando en local.");
    }
    wasOnline = online;
  }
  window.addEventListener("online", refreshNet);
  window.addEventListener("offline", refreshNet);

  /* ---------- libro mayor: inventario y órdenes ---------- */
  // Qué productos tocaron las herramientas, a partir de los datos reales que devolvieron.
  function touchedFrom(data) {
    const out = new Map();
    const mark = (name, kind) => { if (typeof name === "string" && out.get(name) !== "write") out.set(name, kind); };
    const list = (v) => Array.isArray(v) ? v : (v && typeof v === "object" ? [v] : []);
    list(data.getProductByName).forEach((p) => mark(p.name, "read"));
    list(data.getLowStockProducts).forEach((p) => mark(p.name, "read"));
    if (data.getSalesSummary && data.getSalesSummary.bestSellingProduct) mark(data.getSalesSummary.bestSellingProduct.name, "read");
    const order = data.createRestockOrder;
    if (order && Array.isArray(order.items)) order.items.forEach((i) => mark(i.productName, "write"));
    return out;
  }
  // Nivel de stock: barra con el stock actual, lo pendiente en la última orden (punteado) y una marca en el mínimo.
  // Escala común a todas las filas para poder compararlas.
  function levelBar(p, scale) {
    const ask = pending.get(p.name) || 0;
    const track = el("span", "lvl-track", null, el("span", "lvl-stock" + (p.lowStock ? " low" : "")), el("span", "lvl-pend"), el("span", "lvl-min"));
    track.style.setProperty("--s", String(p.stock / scale));
    track.style.setProperty("--p", String(ask / scale));
    track.style.setProperty("--m", String(p.minimumStock / scale));
    const bar = el("span", "lvl", null, track);
    bar.setAttribute("aria-hidden", "true");
    bar.title = "stock " + p.stock + " · mínimo " + p.minimumStock + (ask ? " · pendiente en la última orden: " + ask : "");
    return bar;
  }
  function renderProducts() {
    const wrap = $("products");
    const products = inventory;
    {
      const scale = Math.max(1, ...products.map((p) => Math.max(p.stock + (pending.get(p.name) || 0), p.minimumStock)));
      const head = el("tr", "", null,
        ...[["Producto", ""], ["Stock", "num"], ["Mín.", "num"], ["Precio", "num"]].map(([h, c]) => {
          const th = el("th", c, h); th.scope = "col"; return th; }));
      const rows = products.map((p) => {
        const name = el("td", "", p.name);
        if (p.lowStock) name.append(el("span", "low-tag", "▲ BAJO"));
        const mark = touched.get(p.name);
        if (mark) name.append(el("span", "touch-tag", mark === "write" ? "■ EN ORDEN" : "○ CONSULTADO"));
        name.append(levelBar(p, scale));
        return el("tr", [p.lowStock ? "low" : "", mark ? "touched " + mark : ""].join(" ").trim(), null, name, el("td", "num", String(p.stock)),
                  el("td", "num", String(p.minimumStock)), el("td", "num", fmtMoney(p.price)));
      });
      const table = el("table", "", null, el("caption", "sr-only", "Inventario actual"),
                       el("thead", "", null, head), el("tbody", "", null, ...rows));
      const key = el("p", "lvl-key", "▮ stock   ▨ pedido en la última orden   │ mínimo");
      key.setAttribute("aria-hidden", "true");
      wrap.className = "";
      wrap.replaceChildren(table, key);
    }
  }
  async function loadProducts() {
    const wrap = $("products");
    try {
      inventory = (await api("/api/products?size=100")).content;
      renderProducts();
    } catch (e) { wrap.className = "empty"; wrap.textContent = "No se pudo cargar el inventario: " + e.message; }
  }
  async function loadOrders() {
    const wrap = $("orders");
    try {
      const { content: orders } = await api("/api/restock-orders?size=20");
      if (!orders.length) {
        const b = el("button", "link", "Probar: reponer los productos críticos");
        b.type = "button";
        b.onclick = () => { $("msg").value = SUGGESTIONS[1].t; $("msg").focus(); $("msg").scrollIntoView({ block: "center" }); };
        ordersLoaded = true;
        wrap.className = "empty";
        wrap.replaceChildren(el("p", "", "Todavía no hay órdenes. Pídele al agente que reponga stock y aparecerá aquí."), b);
        return;
      }
      // Las órdenes llegan de la más nueva a la más antigua: la primera que menciona un producto es la última pedida.
      pending = new Map();
      orders.forEach((o) => o.items.forEach((i) => { if (!pending.has(i.productName)) pending.set(i.productName, i.quantity); }));
      if (inventory) renderProducts();
      const arrived = ordersLoaded ? orders.filter((o) => !knownOrderIds.has(o.id)).map((o) => o.id) : [];
      arrived.forEach((id) => freshIds.add(id));
      wrap.className = "";
      wrap.replaceChildren(...orders.map((o) => {
        const top = el("div", "top", null, el("strong", "", "#" + o.id), el("span", "st", o.status),
          el("span", "when", new Date(o.createdAt).toLocaleString("es-PE")));
        if (freshIds.has(o.id)) top.append(el("span", "stamp", "NUEVA"));
        return el("div", "order" + (arrived.includes(o.id) ? " fresh" : ""), null, top,
          el("ul", "", null, ...o.items.map((i) => el("li", "", i.quantity + " × " + i.productName))));
      }));
      ordersLoaded = true;
      knownOrderIds = new Set(orders.map((o) => o.id));
    } catch (e) { wrap.className = "empty"; wrap.textContent = "No se pudieron cargar las órdenes: " + e.message; }
  }

  /* ---------- resultado ---------- */
  function fold(summary, text) {
    return el("details", "fold", null, el("summary", "", summary), el("pre", "", text));
  }
  // Misma clasificación que usa el backend en /evaluate.
  function verdict(expected, actual) {
    const e = new Set(expected), a = new Set(actual);
    const missing = expected.some((t) => !a.has(t)), extra = actual.some((t) => !e.has(t));
    if (!missing && !extra) return "CORRECT";
    if (missing && extra) return "WRONG_TOOL";
    return missing ? "MISSING_TOOL" : "UNNECESSARY_TOOL";
  }
  const names = (list) => list.length ? list.map((t) => t + "()").join(", ") : "ninguna";
  // El código es el mismo que devuelve /api/agent/evaluate; la glosa dice en palabras qué salió mal.
  const VERDICT_TEXT = {
    WRONG_TOOL: "eligió otra herramienta",
    MISSING_TOOL: "no usó una herramienta necesaria",
    UNNECESSARY_TOOL: "usó una herramienta de más"
  };

  function step(i, n, title, nodeCls, ...kids) {
    const num = el("span", "step-n", n); num.setAttribute("aria-hidden", "true");
    const li = el("li", "", null, el("span", "node " + (nodeCls || "")),
                  el("div", "tr-h", null, num, el("h3", "", title)), ...kids);
    li.style.setProperty("--i", i);
    return li;
  }
  // Vista compacta de lo que devolvió la base (el JSON completo queda plegado).
  function dataBlock(tool, val) {
    const head = el("p", "data-h", tool + "()");
    if (Array.isArray(val) && val.length && typeof val[0] === "object") {
      const preferred = ["name", "stock", "minimumStock"].filter((k) => k in val[0]);
      const cols = preferred.length ? preferred : Object.keys(val[0]).slice(0, 3);
      const table = el("table", "mini", null,
        el("thead", "", null, el("tr", "", null, ...cols.map((c) => {
          const th = el("th", typeof val[0][c] === "number" ? "num" : "", c); th.scope = "col"; return th; }))),
        el("tbody", "", null, ...val.slice(0, 8).map((row) => el("tr", "", null,
          ...cols.map((c) => el("td", typeof row[c] === "number" ? "num" : "", String(row[c])))))));
      return el("div", "data", null, head, table, el("p", "hint", val.length > 8 ? "… y " + (val.length - 8) + " más" : ""));
    }
    if (val && typeof val === "object" && !Array.isArray(val)) {
      const lines = Object.entries(val).filter(([, v]) => !Array.isArray(v))
        .map(([k, v]) => k + ": " + (v !== null && typeof v === "object" ? JSON.stringify(v) : v));
      if (Array.isArray(val.items)) val.items.forEach((i) => lines.push("  · " + (i.productName || i.productId) + " × " + (i.requestedQuantity ?? i.quantity)));
      if (Array.isArray(val.skipped)) val.skipped.forEach((s) => lines.push("  ○ omitido: " + s.productName + " (stock " + s.currentStock + ", objetivo " + s.targetStock + ")"));
      return el("div", "data", null, head, el("pre", "", lines.join("\n")));
    }
    return el("div", "data", null, head, el("pre", "", JSON.stringify(val)));
  }

  // Parte el tiempo total en tramos del modelo y marcas de herramienta. Las herramientas duran milisegundos, así que
  // todo el tiempo entre marcas es del modelo (decidiendo, leyendo resultados o redactando).
  function timelineFrom(r) {
    // La boleta y el dibujo informan sus pasos ya medidos por el servidor: el modelo y lo que el servidor hizo con lo que devolvió.
    if (r.stages && r.stages.length) {
      return r.stages.map((s) => ({ kind: s.name === "Modelo" ? "model" : "server", label: s.name, ms: s.ms }));
    }
    const total = Math.max(r.executionTimeMs || 0, 0);
    const calls = (r.toolCalls || []).slice().sort((a, b) => a.atMs - b.atMs);
    if (!calls.length) return [{ kind: "model", label: "responde", ms: total }];
    const segs = [];
    let at = 0;
    calls.forEach((c, i) => {
      const ms = Math.max(c.atMs - at, 0);
      segs.push({ kind: "model", label: i === 0 ? "decide" : "lee", ms });
      segs.push({ kind: c.failed ? "fail" : (ALL_TOOLS.find((t) => t.name === c.tool) || {}).kind === "write" ? "write" : "read",
                  label: c.tool + "()" + (c.failed ? " falló" : ""), ms: 0 });
      at = Math.max(c.atMs, at);
    });
    segs.push({ kind: "model", label: "redacta", ms: Math.max(total - at, 0) });
    return segs;
  }
  function renderTimeline(r) {
    const segs = timelineFrom(r);
    const total = segs.reduce((n, s) => n + s.ms, 0) || 1;
    // Una sola barra: el tiempo del modelo en tramos proporcionales y cada herramienta como una marca fina. El nombre de la
    // herramienta ya sale en "Decisión" y en "Datos": aquí solo lo oye un lector de pantalla.
    const items = segs.map((s) => {
      const model = s.kind === "model";
      const timed = model || s.kind === "server";   // las marcas de herramienta no tienen duración propia
      const li = el("li", "tl " + s.kind, null, el("span", "tl-fill"), el("span", timed ? "tl-l" : "sr-only", s.label),
        timed ? el("span", "tl-t", model ? fmtSecs(s.ms) : fmtMs(s.ms)) : "");
      li.style.setProperty("--w", String(s.ms / total));
      return li;
    });
    const fig = el("section", "timeline", null, el("p", "tl-h", "Dónde se fue el tiempo · " + fmtSecs(r.executionTimeMs) + (r.saved ? " (cuando se generó)" : "")),
      el("ol", "tl-bar", null, ...items));
    fig.setAttribute("aria-label", "Dónde se fue el tiempo de la consulta");
    return fig;
  }

  const fmtInt = (n) => new Intl.NumberFormat("es-PE").format(n);
  // Importes muy pequeños (fracciones de centavo): dos cifras significativas, sin notación científica.
  const fmtCost = (currency, n) => currency + " " + new Intl.NumberFormat("es-PE", { maximumSignificantDigits: 2, maximumFractionDigits: 8 }).format(n);
  // Paso "Consumo": tokens medidos por el modelo (no estimados). Una línea resumen siempre visible; el detalle, plegado.
  function tokenStep(i, n, r) {
    const kids = [];
    const t = r.tokens;
    if (!t) {
      kids.push(el("p", "callout", "El modelo no informó los tokens de esta consulta."));
    } else {
      const total = Math.max(t.total, 1);
      const row = (label, v, cls) => {
        const track = el("span", "tk-track", null, el("span", "tk-fill " + cls));
        track.style.setProperty("--w", String(v / total));
        return el("li", "tk", null, el("span", "tk-l", label), track, el("span", "tk-n", fmtInt(v)));
      };
      kids.push(el("ul", "tk-list", null, row("Entrada", t.prompt, "in"), row("Salida", t.completion, "out")),
        el("p", "hint", r.toolsUsed && r.toolsUsed.length
          ? "La entrada incluye las instrucciones y los datos de las herramientas, y se reenvía en cada vuelta."
          : r.toolsUsed
          ? "Sin herramientas hubo dos llamadas al modelo: responder y clasificar la pregunta. Ambas cuentan, y cada una reenvía las instrucciones."
          : r.saved ? "Son los tokens de cuando Gemma hizo este dibujo; ahora no se usó el modelo."
          : "Una sola llamada al modelo: la entrada es la instrucción más lo que pegaste o describiste."));
    }
    // Costo: solo si quien despliega configuró tarifas. Siempre se rotula como estimación, nunca como un cobro.
    const c = r.cost;
    if (c && (c.local != null || c.cloud != null)) {
      const lines = [];
      if (c.local != null) lines.push(el("li", "", "En tu laptop (electricidad): " + fmtCost(c.currency, c.local)));
      if (c.cloud != null) lines.push(el("li", "", "Los mismos tokens en la nube: " + fmtCost(c.currency, c.cloud)));
      kids.push(el("ul", "tk-cost", null, ...lines), el("p", "hint", "Estimado con las tarifas de la configuración; no es un cobro real."));
    }
    kids.push(el("p", "tk-session", session.queries
      ? "Desde que abriste la página: " + fmtInt(session.queries) + (session.queries === 1 ? " consulta · " : " consultas · ") +
        fmtInt(session.prompt + session.completion) + " tokens"
      : "Desde que abriste la página: sin consultas con tokens todavía."));
    const summary = t ? fmtInt(t.total) + " tokens · entrada " + fmtInt(t.prompt) + " · salida " + fmtInt(t.completion) : "sin cifras del modelo";
    return step(i, n, "Consumo", "", el("details", "consumo", null, el("summary", "", summary), ...kids));
  }

  // Suma al consumo de la sesión lo que midió el modelo en esta tarea (consulta, boleta o dibujo).
  function countTokens(r) {
    // Un dibujo guardado no usa el modelo ahora: no suma al consumo de la sesión.
    if (r.tokens && !r.saved) { session.queries += 1; session.prompt += r.tokens.prompt; session.completion += r.tokens.completion; }
  }
  // Las tres tareas muestran su resultado igual: lo que se pidió, dónde se fue el tiempo y los pasos del registro.
  function resultArticle(title, r, steps) {
    return el("article", "answer", null, el("p", "q", title), renderTimeline(r), el("ol", "trace", null, ...steps));
  }

  function renderAnswer(question, r) {
    countTokens(r);
    const used = new Set(r.toolsUsed);
    const data = r.data || {};
    const created = data.createRestockOrder;
    const wrote = used.has("createRestockOrder");

    // 02 · DECISIÓN
    const sockets = el("ul", "sockets", null, ...ALL_TOOLS.map((t) => {
      const on = used.has(t.name);
      const li = el("li", "socket" + (on ? " on " + t.kind : ""), (on ? "✓ " : "") + (t.kind === "write" ? "■ " : "○ ") + t.name + "()");
      li.append(el("span", "sr-only", on ? " (elegida)" : " (no usada)"));
      return li;
    }));
    const decisionKids = [sockets];
    const expected = EXPECTED[question];
    if (expected) {
      const v = verdict(expected, r.toolsUsed);
      const ok = v === "CORRECT";
      // Si coincide basta con decirlo: las herramientas ya se ven marcadas arriba. Solo si difieren se detalla qué se esperaba.
      decisionKids.push(ok
        ? el("p", "cmp", null, el("span", "good", "✓ Coincide con lo esperado"))
        : el("p", "cmp", null, el("span", "", "esperado " + names(expected) + "  ·  real " + names(r.toolsUsed) + "  →  "), el("span", "bad", "✗ " + v + (VERDICT_TEXT[v] ? " · " + VERDICT_TEXT[v] : ""))));
    }
    if (!r.toolsUsed.length) {
      decisionKids.push(r.intent === "OUT_OF_SCOPE"
        ? el("p", "callout ok", "Sin herramientas: correcto, la pregunta no trata de inventario ni ventas.")
        : el("p", "callout", "Sin herramientas: el modelo respondió solo con su propio conocimiento, sin consultar la base de datos. Verifica la respuesta."));
    }
    if (r.thinking) decisionKids.push(fold("Razonamiento del modelo (thinking)", r.thinking));

    // 03 · DATOS
    const dataKids = Object.keys(data).length
      ? Object.entries(data).map(([tool, val]) => dataBlock(tool, val))
      : [el("p", "callout", "No hay datos de la base: la respuesta no se apoya en ninguna consulta.")];
    if (r.errors && r.errors.length) dataKids.push(fold("Errores de tools (" + r.errors.length + ")", r.errors.join("\n")));
    if (Object.keys(data).length) dataKids.push(fold("JSON completo devuelto por las tools", JSON.stringify(data, null, 2)));

    // 04 · EFECTO: solo si hubo un intento de escritura; una consulta de lectura lo dice en la línea de la respuesta.
    const skipped = created && Array.isArray(created.skipped) ? created.skipped : [];
    const effect = created
      ? el("p", "effect write", "■ Se creó la orden #" + created.id + " con " + created.items.length + " producto(s). Aparece en el libro mayor (B)."
          + (skipped.length ? " Se omitió " + skipped.map((s) => s.productName).join(", ") + ": ya alcanza el objetivo." : ""))
      : wrote ? el("p", "effect", "■ La herramienta de escritura falló: no se creó ninguna orden.") : null;

    // 05 · RESPUESTA
    const meta = [r.intent ? "intención " + r.intent : null, r.model, effect ? null : "solo lectura"].filter(Boolean).join("  ·  ");

    // La numeración sigue a los pasos que de verdad se muestran.
    let k = 1;
    const num = () => String(++k).padStart(2, "0");
    const steps = [
      step(0, num(), "Decisión", r.toolsUsed.length ? "decision" : "alert", ...decisionKids),
      step(1, num(), "Datos", Object.keys(data).length ? "verified" : "alert", ...dataKids)];
    if (effect) steps.push(step(2, num(), "Efecto", created ? "decision" : "", effect));
    // La clase deja que, en un teléfono, lo que se preguntó vaya primero y el registro técnico quede debajo.
    const respuesta = step(3, num(), "Respuesta", "", el("p", "msg", r.message || "(sin texto)"), el("p", "meta", meta));
    respuesta.className = "respuesta";
    steps.push(respuesta);
    steps.push(tokenStep(4, num(), r));

    return el("article", "answer", null,
      el("p", "q", "“" + question + "”"),
      renderTimeline(r),
      el("ol", "trace", null, ...steps));
  }
  function describeError(e) {
    const raw = e.message || "";
    // Los mensajes del servidor son seguros y dicen qué hacer (Ollama apagado, modelo sin descargar, modelo no permitido).
    if (e.code === "MODEL_UNAVAILABLE") return { title: "El modelo local no está disponible", hint: raw };
    if (e.code === "MODEL_BUSY") {
      // "Reintenta en unos segundos" engaña tras cancelar un dibujo: el modelo sigue con él hasta unos 2 minutos.
      const since = cancelledDrawingAt === null ? Infinity : (performance.now() - cancelledDrawingAt) / 1000;
      return { title: "El modelo está ocupado", hint: since < 150
        ? "Cancelaste un dibujo hace " + Math.round(since) + " s. El modelo termina de dibujarlo y puede tardar hasta 2 minutos; puedes reintentar mientras tanto."
        : raw };
    }
    if (e.code === "MODEL_NOT_ALLOWED") return { title: "Ese modelo no está permitido", hint: raw };
    if (e.code === "VALIDATION_ERROR" || e.code === "MALFORMED_REQUEST") return { title: "Revisa la consulta", hint: raw };
    if (e.code === "BUSINESS_RULE_VIOLATION") return { title: "El negocio no acepta esa petición", hint: raw };
    if (!e.status) return { title: "No se pudo contactar con la aplicación",
      hint: "Comprueba que sigue en ejecución en este mismo equipo." };
    return { title: "El agente no pudo completar la consulta", hint: "Reintenta. Si persiste, revisa el detalle técnico." };
  }
  function renderError(question, e) {
    const box = el("article", "answer error");
    box.append(el("p", "q", "“" + question + "”"));
    if (e.name === "AbortError") { box.append(el("p", "msg", "Consulta cancelada.")); return box; }
    const d = describeError(e);
    const retry = el("button", "btn", "Reintentar"); retry.type = "button"; retry.onclick = () => ask();
    box.append(el("p", "msg", d.title), el("p", "hint", d.hint), el("div", "row", null, retry),
               fold("Detalle técnico", (e.code ? e.code + "\n" : "") + (e.message || "")));
    return box;
  }

  /* ---------- leer una boleta: la IA extrae, el servidor verifica ---------- */
  const RECEIPT_EXAMPLES = {
    cuadra: "DISTRIBUIDORA TECNO SAC  RUC 20512345678\nBoleta 0001-004521        Fecha: 03/10/2026\nCANT  DESCRIPCION             P.UNIT    IMPORTE\n2     Teclado Logitech        180.00    360.00\n1     Mouse MX Master         450.00    450.00\n3     Webcam HD               120.00    360.00\nTOTAL S/ 1170.00",
    delivery: "TIENDA EL SOL  Tel 987654321  RUC 10456789012\nBoleta B001-00912   09/10/2026\nMonitor Dell 24      1    700.00\nAuriculares Sony     2    250.00\nDelivery                   15.00\nTOTAL                    1215.00"
  };
  let receiptController = null;
  // El modelo atiende una cosa a la vez y hay un solo resultado: mientras una tarea corre, las demás no se pueden lanzar.
  function lockModel(locked) {
    taskBusy = locked;
    ["send", "receipt-read", "image-draw", "background-file", "image-style", "model"].forEach((id) => { $(id).disabled = locked; });
    $("background-remove").disabled = locked || !validPhoto(selectedPhoto());
    TABS.forEach((t) => { $("tab-" + t).disabled = locked; });
    $("task-busy-note").hidden = !locked;
    $("rec").disabled = locked || !voiceSupported() || transcribing;
  }
  function renderReceipt(text, r) {
    countTokens(r);
    const head = el("tr", "", null, ...[["Línea leída", ""], ["Cant.", "num"], ["P. unit.", "num"], ["Importe", "num"], ["En el inventario", ""]].map(([h, c]) => {
      const th = el("th", c, h); th.scope = "col"; return th; }));
    const rows = r.lines.map((l) => el("tr", l.match ? "" : "no-match", null, el("td", "", l.description),
      el("td", "num", String(l.quantity)), el("td", "num", l.unitPrice.toFixed(2)), el("td", "num", l.lineTotal.toFixed(2)),
      el("td", "", l.match ? "✓ " + l.match.productName : "— sin coincidencia")));
    const table = el("table", "mini", null, el("caption", "sr-only", "Líneas leídas de la boleta"), el("thead", "", null, head), el("tbody", "", null, ...rows));
    const read = el("p", "effect", r.lines.length + (r.lines.length === 1 ? " línea" : " líneas") + " leída(s) por el modelo" +
      (r.declaredTotal == null ? "; no encontró el total." : "; la boleta dice " + r.declaredTotal.toFixed(2) + " de total."));
    const sums = el("p", "rc-sums", "Las líneas suman " + r.computedTotal.toFixed(2) + " · la boleta dice " +
      (r.declaredTotal == null ? "(no se encontró total)" : r.declaredTotal.toFixed(2)));
    // Si hay total y no cuadra, el aviso del servidor ya dice las dos sumas y la diferencia: no se repiten.
    const check = [!r.balanced && r.declaredTotal != null ? "" : sums, r.lines.length ? table : ""];
    if (r.warnings.length) check.push(el("ul", "rc-warn", null, ...r.warnings.map((w) => el("li", "", w))));
    const status = el("p", "rc-status " + (r.balanced ? "ok" : "warn"), r.balanced ? "✓ Cuadra" : "⚠ No cuadra: revísalo");
    const resultado = step(2, "04", "Resultado", "", status, el("p", "meta", r.model + "  ·  solo lectura: no se registró ninguna venta"));
    resultado.className = "respuesta";
    const first = (text.split("\n").find((l) => l.trim()) || "").trim();
    return resultArticle("Leer boleta · “" + (first.length > 60 ? first.slice(0, 60).trimEnd() + "…" : first) + "”", r, [
      step(0, "02", "Lectura", "decision", read,
        el("p", "hint", "Un modelo pequeño puede equivocarse en un número: por eso el servidor lo comprueba en el paso siguiente.")),
      step(1, "03", "Verificación", r.balanced ? "verified" : "alert", ...check),
      resultado,
      tokenStep(3, "05", r)]);
  }
  async function readReceipt() {
    if (taskBusy) return;
    selectTab("receipt", false);
    const text = $("receipt-text").value.trim();
    const out = $("result");
    if (!text) { out.replaceChildren(el("p", "callout", "Pega el texto de una boleta primero.")); return; }
    if (receiptController) return;
    receiptController = new AbortController();
    lockModel(true); out.setAttribute("aria-busy", "true");
    out.replaceChildren(el("div", "waiting", null, el("div", "wait-bar"), el("p", "wait-txt", "El modelo local está leyendo la boleta; suele tardar entre 7 y 20 s.")));
    try {
      const body = { text };
      const model = $("model").value.trim();
      if (model) body.model = model;
      const r = await api("/api/receipts/read", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body), signal: receiptController.signal });
      out.replaceChildren(renderReceipt(text, r));
      announce(r.balanced ? "Boleta leída: las líneas cuadran con el total." : "Boleta leída: no cuadra, revisa los avisos.");
    } catch (e) {
      const d = describeError(e);
      const box = el("div", "callout", null, el("strong", "", d.title + ". "), d.hint);
      box.setAttribute("role", "alert");
      out.replaceChildren(box);
    } finally {
      receiptController = null; lockModel(false); out.setAttribute("aria-busy", "false");
      out.scrollIntoView({ block: "nearest" });
      out.focus({ preventScroll: true });
    }
  }
  $("receipt-read").onclick = readReceipt;
  $("receipt-ex1").onclick = () => { $("receipt-text").value = RECEIPT_EXAMPLES.cuadra; };
  $("receipt-ex2").onclick = () => { $("receipt-text").value = RECEIPT_EXAMPLES.delivery; };

  /* ---------- voz: se graba en el navegador, Gemma transcribe en tu equipo y tú confirmas el texto ---------- */
  const MAX_REC_SECONDS = 30;       // el servidor admite más de un minuto; para una pregunta sobra y acota el tiempo del modelo
  const REC_RATE = 16000;           // 16 kHz mono es lo que necesita el reconocimiento y mantiene el audio pequeño
  let recorder = null, recStream = null, recTick = null, recStop = null, recStart = 0, transcribing = false;

  // Pasa cualquier AudioBuffer a mono y a 16 kHz promediando (así no se cuelan frecuencias que sobran) y lo codifica como WAV.
  const monoOf = (buf) => {
    const out = new Float32Array(buf.length);
    for (let c = 0; c < buf.numberOfChannels; c++) {
      const d = buf.getChannelData(c);
      for (let i = 0; i < buf.length; i++) out[i] += d[i] / buf.numberOfChannels;
    }
    return out;
  };
  const resampleTo = (samples, from, to) => {
    if (from === to) return samples;
    const ratio = from / to, out = new Float32Array(Math.max(1, Math.round(samples.length / ratio)));
    for (let i = 0; i < out.length; i++) {
      const a = Math.floor(i * ratio), b = Math.max(a + 1, Math.min(samples.length, Math.floor((i + 1) * ratio)));
      let sum = 0;
      for (let j = a; j < b && j < samples.length; j++) sum += samples[j];
      out[i] = sum / Math.max(1, Math.min(b, samples.length) - a);
    }
    return out;
  };
  function encodeWav(samples, rate) {
    const bytes = new ArrayBuffer(44 + samples.length * 2), v = new DataView(bytes);
    const text = (at, s) => { for (let i = 0; i < s.length; i++) v.setUint8(at + i, s.charCodeAt(i)); };
    text(0, "RIFF"); v.setUint32(4, 36 + samples.length * 2, true); text(8, "WAVE"); text(12, "fmt ");
    v.setUint32(16, 16, true); v.setUint16(20, 1, true); v.setUint16(22, 1, true);          // PCM, mono
    v.setUint32(24, rate, true); v.setUint32(28, rate * 2, true); v.setUint16(32, 2, true); v.setUint16(34, 16, true);
    text(36, "data"); v.setUint32(40, samples.length * 2, true);
    for (let i = 0; i < samples.length; i++) v.setInt16(44 + i * 2, Math.round(Math.max(-1, Math.min(1, samples[i])) * 32767), true);
    return new Uint8Array(bytes);
  }

  const voiceSupported = () => servedByBackend && !!(navigator.mediaDevices && navigator.mediaDevices.getUserMedia)
    && typeof MediaRecorder !== "undefined" && typeof AudioContext !== "undefined";
  function voiceNote(text, kind) {
    const n = $("voice-note");
    n.hidden = !text; n.textContent = text || "";
    n.className = "hint" + (kind ? " " + kind : "");
  }
  function setRec(state) {   // idle | recording | transcribing
    const b = $("rec");
    b.setAttribute("aria-pressed", String(state === "recording"));
    b.disabled = state === "transcribing";
    b.className = "btn btn-quiet" + (state === "recording" ? " on" : "");
    b.textContent = state === "recording" ? "Detener · 0:00" : state === "transcribing" ? "Transcribiendo…" : "Hablar";
  }
  function releaseMic() {
    clearInterval(recTick); clearTimeout(recStop);
    if (recStream) recStream.getTracks().forEach((t) => t.stop());   // apaga el micrófono: el indicador del navegador se va
    recStream = null;
  }
  async function startRecording() {
    voiceNote("");
    try {
      recStream = await navigator.mediaDevices.getUserMedia({ audio: true });
    } catch (e) {
      const denied = e && (e.name === "NotAllowedError" || e.name === "SecurityError");
      voiceNote(denied ? "No hay permiso para usar el micrófono. Permítelo en el navegador e inténtalo de nuevo."
        : "No se encontró ningún micrófono.", "warn");
      return;
    }
    const chunks = [];
    recorder = new MediaRecorder(recStream);
    recorder.ondataavailable = (e) => { if (e.data && e.data.size) chunks.push(e.data); };
    recorder.onstop = () => transcribe(chunks);
    recorder.start();
    recStart = performance.now();
    setRec("recording");
    voiceNote("Grabando… se transcribe en tu equipo; el audio no sale de él.");
    recTick = setInterval(() => {
      const s = Math.floor((performance.now() - recStart) / 1000);
      $("rec").textContent = "Detener · " + Math.floor(s / 60) + ":" + String(s % 60).padStart(2, "0");
    }, 500);
    recStop = setTimeout(stopRecording, MAX_REC_SECONDS * 1000);
  }
  function stopRecording() {
    if (recorder && recorder.state !== "inactive") recorder.stop();
    releaseMic();
  }
  async function transcribe(chunks) {
    transcribing = true; setRec("transcribing");
    voiceNote("Transcribiendo con el modelo local…");
    try {
      const ctx = new AudioContext();
      let wav;
      try {
        const decoded = await ctx.decodeAudioData(await new Blob(chunks).arrayBuffer());
        wav = encodeWav(resampleTo(monoOf(decoded), decoded.sampleRate, REC_RATE), REC_RATE);
      } finally { if (ctx.close) ctx.close(); }
      const model = $("model").value.trim();
      const r = await api("/api/voice/transcribe" + (model ? "?model=" + encodeURIComponent(model) : ""),
        { method: "POST", headers: { "Content-Type": "audio/wav" }, body: wav });
      if (!r.text) {
        voiceNote("No se entendió nada. Acércate al micrófono e inténtalo de nuevo.", "warn");
        announce("No se entendió nada en el audio.");
      } else {
        // No se envía sola: el modelo puede oír mal una palabra, así que el texto queda en la caja para revisarlo.
        $("msg").value = r.text; $("msg").focus();
        voiceNote("Oído: «" + r.text + "». Revisa el texto y pulsa Preguntar.");
        announce("Texto transcrito: " + r.text + ". Revísalo y pulsa Preguntar.");
      }
    } catch (e) {
      voiceNote(describeError(e).title + (describeError(e).hint ? ". " + describeError(e).hint : ""), "warn");
    } finally {
      transcribing = false; setRec("idle");
    }
  }
  if (voiceSupported()) {
    $("rec").onclick = () => { if (transcribing) return; return recStream ? stopRecording() : startRecording(); };
  } else {
    $("rec").disabled = true;
    $("rec").title = servedByBackend ? "Este navegador no puede grabar audio" : "Abre la página desde http://localhost:8080 para usar el micrófono";
  }

  /* ---------- crear una imagen: Gemma dibuja en SVG y el servidor lo reconstruye con piezas permitidas ---------- */
  // Descripciones sobre el tema de la charla y de la tienda (el lugar, el inventario y la idea de una IA sin internet); se probaron con
  // el modelo real y dan dibujos reconocibles en la paleta de la aplicación.
  const IMAGE_EXAMPLES = {
    ayacucho: "Los Andes de Ayacucho al atardecer con una laptop pequeña en primer plano",
    inventario: "Un estante con cajas de productos y una caja con una barra de stock casi vacía",
    sinInternet: "Una laptop abierta con un candado y el símbolo de Wi-Fi tachado, para mostrar una IA que funciona sin internet"
  };
  let imageController = null, imageTick = null, imageJobId = null;
  const POLL_MS = 2000;   // cada cuánto se pregunta cómo va el dibujo
  let cancelledDrawingAt = null;   // cuándo se canceló un dibujo: el modelo sigue ocupado con él un rato
  // El SVG nunca se inserta como HTML: viaja como data URI dentro de un <img>, donde el navegador además no ejecuta scripts.
  const svgUri = (svg) => "data:image/svg+xml;charset=utf-8," + encodeURIComponent(svg);
  function renderImage(r, prompt) {
    countTokens(r);
    const again = r.saved ? el("button", "btn", "Generar de nuevo con el modelo") : null;
    if (again) { again.type = "button"; again.onclick = () => drawImage(true); }
    const uri = svgUri(r.svg);
    const img = el("img", "dibujo-img");
    img.src = uri;
    img.alt = "Dibujo creado a partir de: " + prompt;
    const dl = el("a", "btn btn-quiet", "Descargar SVG");
    dl.href = uri; dl.download = "dibujo.svg";
    const figure = el("figure", "dibujo", null, img, el("figcaption", "", null,
      el("p", "meta", r.model + "  ·  dibujo vectorial hecho por la IA, puede salir imperfecto"), el("div", "row", null, dl, ...(again ? [again] : []))));
    const resultado = step(2, "04", "Resultado", "", figure);
    resultado.className = "respuesta";
    const rebuilt = r.removed > 0
      ? el("p", "callout", "Por seguridad se descartaron " + r.removed + " elemento(s) del dibujo que no están permitidos.")
      : el("p", "callout ok", "El servidor lo reconstruyó solo con piezas permitidas (sin scripts, enlaces ni estilos). No se quitó nada.");
    return resultArticle("Crear imagen · “" + prompt + "”", r, [
      step(0, "02", "Dibujo", "decision",
        ...(r.saved ? [el("p", "callout", "Dibujo guardado: Gemma lo hizo en " + fmtSecs(r.executionTimeMs) + " antes de la charla. Ahora no se ejecutó el modelo, por eso aparece al instante.")] : []),
        el("p", "effect", "Gemma escribió el dibujo como código SVG: formas, no píxeles."),
        el("p", "hint", "Lo que escribe el modelo no es de fiar: nunca se muestra tal cual.")),
      step(1, "03", "Reconstrucción", r.removed > 0 ? "alert" : "verified", rebuilt),
      resultado,
      tokenStep(3, "05", r)]);
  }
  // Dibujos ya hechos por el modelo real (gallery.json): una descripción igual a un ejemplo se muestra al instante, sin esperar 1-2 minutos.
  let gallery = new Map();
  async function loadGallery() {
    try {
      const list = await api("gallery.json");
      gallery = new Map(list.map((g) => [g.prompt, { ...g, saved: true }]));
    } catch (_) { /* sin galería, todo se dibuja con el modelo como siempre */ }
  }
  async function drawImage(fresh) {
    if (taskBusy) return;
    selectTab("image", false);
    const prompt = $("image-text").value.trim();
    const out = $("result");
    const style = $("image-style").value || "ILLUSTRATION";
    if (fresh !== true && style === "ILLUSTRATION" && gallery.has(prompt)) {
      out.replaceChildren(renderImage(gallery.get(prompt), prompt));
      announce("Dibujo guardado listo. Para que Gemma lo dibuje de nuevo usa Generar de nuevo con el modelo.");
      out.scrollIntoView({ block: "nearest" });
      out.focus({ preventScroll: true });
      return;
    }
    if (!prompt) { out.replaceChildren(el("p", "callout", "Describe primero qué quieres dibujar.")); return; }
    if (imageController) return;
    imageController = new AbortController();
    const idle = () => {
      imageController = null; imageJobId = null; clearInterval(imageTick);
      lockModel(false); $("image-cancel").hidden = true; out.setAttribute("aria-busy", "false");
    };
    lockModel(true);
    $("image-cancel").hidden = false; out.setAttribute("aria-busy", "true");
    const clock = el("div", "clock", "00:00");
    out.replaceChildren(el("div", "waiting", null, clock, el("div", "wait-bar"),
      el("p", "wait-txt", "Gemma está dibujando. Suele tardar entre 1 y 2 minutos en CPU; puedes cancelar.")));
    announce("Dibujando. Puede tardar entre 1 y 2 minutos.");
    const t0 = performance.now();
    imageTick = setInterval(() => { clock.textContent = fmtClock(Math.round((performance.now() - t0) / 1000)); }, 500);
    try {
      const body = { prompt };
      if (style !== "ILLUSTRATION") body.style = style;
      const model = $("model").value.trim();
      if (model) body.model = model;
      // El dibujo corre en el servidor: se recibe un id enseguida y se pregunta cómo va hasta que termina.
      const signal = imageController.signal;
      imageJobId = (await api("/api/images/jobs", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body), signal })).id;
      let job;
      for (;;) {
        job = await api("/api/images/jobs/" + encodeURIComponent(imageJobId), { signal });
        if (job.status !== "RUNNING") break;
        await sleep(POLL_MS, signal);
      }
      if (job.status === "FAILED") throw apiError(job.error.status, job.error.body);
      if (job.status === "CANCELLED") throw abortError();
      out.replaceChildren(renderImage(job.image, prompt));
      announce("Dibujo listo.");
    } catch (e) {
      if (e.name === "AbortError") {
        cancelledDrawingAt = performance.now();
        out.replaceChildren(el("p", "callout", "Cancelado. El modelo termina el dibujo aunque canceles, así que seguirá ocupado hasta unos 2 minutos."));
        announce("Dibujo cancelado.");
      } else {
        // El 422 de aquí es "el modelo no devolvió un dibujo utilizable": con el título genérico de negocio no se entendería.
        const d = e.code === "BUSINESS_RULE_VIOLATION" ? { title: "No se pudo crear el dibujo", hint: e.message } : describeError(e);
        const box = el("div", "callout", null, el("strong", "", d.title + ". "), d.hint);
        box.setAttribute("role", "alert");
        out.replaceChildren(box);
      }
    } finally {
      idle();
      out.scrollIntoView({ block: "nearest" });
      out.focus({ preventScroll: true });
    }
  }
  $("image-draw").onclick = () => drawImage();   // sin argumentos: un clic no debe pasar el evento como si fuera "de nuevo"
  $("image-cancel").onclick = () => {
    if (!imageController) return;
    const id = imageJobId;
    imageController.abort();
    // Avisa al servidor para que deje de guardar el resultado; el modelo igualmente termina lo que escribía.
    if (id) fetch("/api/images/jobs/" + encodeURIComponent(id), { method: "DELETE" }).catch(() => {});
  };
  $("image-ex1").onclick = () => { $("image-text").value = IMAGE_EXAMPLES.ayacucho; };
  $("image-ex2").onclick = () => { $("image-text").value = IMAGE_EXAMPLES.inventario; };
  $("image-ex3").onclick = () => { $("image-text").value = IMAGE_EXAMPLES.sinInternet; };

  const photoData = (file) => new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result);
    reader.onerror = () => reject(new Error("No se pudo leer la foto."));
    reader.readAsDataURL(file);
  });
  const selectedPhoto = () => $("background-file").files && $("background-file").files[0];
  const validPhoto = (file) => file && ["image/png", "image/jpeg"].includes(file.type) && file.size > 0 && file.size <= 6 * 1024 * 1024;
  let photoRevision = 0;
  $("background-file").onchange = async () => {
    const revision = ++photoRevision;
    const file = selectedPhoto();
    const preview = $("background-preview");
    preview.hidden = true; preview.src = "";
    $("background-upload-symbol").hidden = false;
    $("background-remove").disabled = true;
    if (activeTask === "background") $("result").replaceChildren();
    taskResults.delete("background");
    if (!file) { $("background-selection").textContent = "Todavía no has seleccionado una foto."; return; }
    if (!validPhoto(file)) {
      $("background-selection").textContent = "Elige una foto PNG o JPEG de hasta 6 MB. Este archivo no se puede procesar.";
      announce("El archivo seleccionado no se puede procesar."); return;
    }
    $("background-selection").textContent = file.name + " · " + (file.size / 1024 / 1024).toFixed(1) + " MB";
    try {
      const uri = await photoData(file);
      if (revision !== photoRevision) return;
      preview.src = uri; preview.hidden = false;
      $("background-upload-symbol").hidden = true;
      $("background-remove").disabled = taskBusy;
      announce("Foto seleccionada. Ya puedes quitar el fondo.");
    } catch (_) {
      if (revision === photoRevision) $("background-selection").textContent = "No se pudo leer la foto. Elige otro archivo.";
    }
  };
  const STYLE_HELP = {
    ILLUSTRATION: "Una escena con un protagonista y un fondo sencillo.",
    ICON: "Un objeto centrado y sin texto, con una silueta fácil de reconocer.",
    DIAGRAM: "Hasta cuatro bloques conectados, con etiquetas breves."
  };
  $("image-style").onchange = () => { $("image-style-help").textContent = STYLE_HELP[$("image-style").value] || STYLE_HELP.ILLUSTRATION; };
  let removingBackground = false;
  $("background-remove").onclick = async () => {
    if (removingBackground || taskBusy) return;
    selectTab("background", false);
    const out = $("result");
    const file = selectedPhoto();
    const warn = (message) => {
      const box = el("p", "callout", message); box.setAttribute("role", "alert"); out.replaceChildren(box);
      announce(message);
    };
    if (!file) { warn("Selecciona primero una foto PNG o JPEG."); return; }
    if (!validPhoto(file)) {
      warn("Selecciona una foto PNG o JPEG de hasta 6 MB."); return;
    }
    removingBackground = true; lockModel(true); out.setAttribute("aria-busy", "true");
    out.replaceChildren(el("p", "waiting", "Quitando el fondo en tu laptop con un modelo especializado…"));
    announce("Quitando el fondo. La foto se procesa en tu laptop.");
    try {
      const original = await photoData(file);
      const r = await api("/api/images/remove-background", {
        method: "POST", headers: { "Content-Type": file.type }, body: file
      });
      if (!r.pngBase64) throw new Error("No se recibió una imagen recortada.");
      const uri = "data:image/png;base64," + r.pngBase64;
      const picture = (title, src) => {
        const img = el("img", "cutout-photo"); img.src = src; img.alt = title;
        return el("figure", "cutout-figure", null, img, el("figcaption", "", title));
      };
      const download = el("a", "btn btn-primary", "Descargar PNG transparente");
      download.href = uri; download.download = "foto-sin-fondo.png";
      out.replaceChildren(el("section", "cutout-result", null,
        el("h2", "", "Fondo eliminado"),
        el("p", "meta", r.model + " · " + fmtSecs(r.executionTimeMs) + " · sin enviar la foto a internet"),
        el("div", "cutout-comparison", null, picture("Original", original), picture("Sin fondo · transparencia", uri)),
        el("p", "hint", "Revisa los bordes: cabello, cristales y fondos complejos pueden necesitar retoques."), download));
      announce("Foto lista. Compara el resultado y descarga el PNG transparente.");
    } catch (e) {
      warn(e.code === "MODEL_UNAVAILABLE" ? e.message : "No se pudo quitar el fondo. " + (e.code ? describeError(e).title : e.message));
    } finally {
      removingBackground = false; lockModel(false); out.setAttribute("aria-busy", "false");
      out.scrollIntoView({ block: "nearest" }); out.focus({ preventScroll: true });
    }
  };

  async function ask() {
    if (taskBusy) return;
    selectTab("ask", false);
    const question = $("msg").value.trim();
    if (!question || controller) return;
    controller = new AbortController();
    touched = new Map(); freshIds = new Set();   // las marcas y sellos son de la consulta anterior
    lockModel(true); $("cancel").hidden = false;
    const res = $("result");
    const clock = el("div", "clock", "00:00");
    const hint = el("p", "wait-txt", "Enviando la pregunta al modelo local…");
    const live = el("ul", "live-steps");
    let writing = false;   // ya terminó alguna herramienta: lo que falta es la redacción
    // Barra indeterminada: el backend no informa del avance, así que no se simula un porcentaje.
    const bar = el("div", "wait-bar"); bar.setAttribute("aria-hidden", "true");
    res.replaceChildren(el("div", "waiting", null, clock, bar, hint, live));
    res.setAttribute("aria-busy", "true");
    announce("Consultando al modelo local. Puede tardar desde unos segundos hasta un par de minutos.");
    res.scrollIntoView({ block: "nearest" });
    const t0 = performance.now();
    timer = setInterval(() => {
      const s = Math.round((performance.now() - t0) / 1000);
      clock.textContent = fmtClock(s);
      if (s >= 20 && !writing) hint.textContent = "Sigue trabajando: encadena varias llamadas (herramientas y respuesta). En CPU puede tardar desde unos segundos hasta un par de minutos.";
    }, 500);

    const body = { message: question, thinking: $("thinking").checked };
    const model = $("model").value.trim();
    if (model) body.model = model;
    try {
      // Cada avance es real: el modelo empezó, o terminó una herramienta (con lo que tardó hasta ese momento).
      const r = await askStream(body, controller.signal, (p) => {
        if (p.phase === "MODEL") {
          hint.textContent = "El modelo está decidiendo qué herramienta usar y consultando la base de datos.";
        } else if (p.phase === "TOOL") {
          writing = true;
          live.append(el("li", p.failed ? "fail" : "ok", (p.failed ? "✗ " : "✓ ") + p.detail + "()" + (p.failed ? " falló" : "") + " · " + fmtSecs(p.atMs)));
          hint.textContent = "Datos listos: el modelo está redactando la respuesta.";
          announce("Herramienta " + p.detail + (p.failed ? " falló." : " terminada.") + " El modelo redacta la respuesta.");
        }
      });
      touched = touchedFrom(r.data || {});
      res.replaceChildren(renderAnswer(question, r));
      const said = (r.message || "").length > 140 ? r.message.slice(0, 140).trimEnd() + "…" : (r.message || "");
      announce("Respuesta lista. " + (r.toolsUsed.length ? "Herramientas usadas: " + r.toolsUsed.join(", ") + "." : "No se usaron herramientas.")
               + " " + said);
    } catch (e) {
      res.replaceChildren(renderError(question, e));
      announce(e.name === "AbortError" ? "Consulta cancelada." : "Error: " + describeError(e).title);
    } finally {
      res.setAttribute("aria-busy", "false");
      res.scrollIntoView({ block: "nearest" });
      res.focus({ preventScroll: true });
      clearInterval(timer); controller = null;
      lockModel(false); $("cancel").hidden = true;
      loadProducts(); loadOrders(); refreshStatus();
    }
  }

  $("send").onclick = ask;
  $("cancel").onclick = () => controller && controller.abort();
  $("msg").addEventListener("keydown", (e) => { if (e.key === "Enter" && (e.ctrlKey || e.metaKey)) ask(); });
  SUGGESTIONS.forEach((s) => {
    const b = el("button", "ex", s.t); b.type = "button";
    b.onclick = () => { $("msg").value = s.t; $("msg").focus(); };
    $(s.trap ? "chips-trap" : "chips").append(el("li", "", null, b));
  });
  // En pantallas estrechas los ejemplos empiezan plegados para que el resultado quede cerca.
  if (matchMedia("(max-width: 700px)").matches) $("examples").open = false;
  // Pestañas: una tarea a la vez, y el resultado siempre en el mismo lugar. Flechas, Inicio y Fin cambian de pestaña (patrón WAI-ARIA).
  function selectTab(name, focus) {
    if (taskBusy && name !== activeTask) return;
    if (name !== activeTask) {
      const result = $("result");
      taskResults.set(activeTask, Array.from(result.children));
      result.replaceChildren(...(taskResults.get(name) || []));
      activeTask = name;
    }
    TABS.forEach((t) => {
      const on = t === name;
      $("tab-" + t).setAttribute("aria-selected", String(on));
      $("tab-" + t).tabIndex = on ? 0 : -1;
      $("panel-" + t).hidden = !on;
    });
    $("model-options").hidden = name === "background";
    if (focus) $("tab-" + name).focus();
  }
  TABS.forEach((t, i) => {
    $("tab-" + t).onclick = () => selectTab(t, false);
    $("tab-" + t).addEventListener("keydown", (e) => {
      const to = { ArrowRight: (i + 1) % TABS.length, ArrowLeft: (i + TABS.length - 1) % TABS.length, Home: 0, End: TABS.length - 1 }[e.key];
      if (to === undefined) return;
      e.preventDefault();
      selectTab(TABS[to], true);
    });
  });

  selectTab("ask", false);
  $("background-remove").disabled = !validPhoto(selectedPhoto());

  refreshNet();
  if (servedByBackend) {
    refreshStatus(); loadProducts(); loadOrders(); loadGallery();
    setInterval(refreshStatus, 20000);
    // Al volver a la pestaña (los temporizadores se frenan en segundo plano) se actualiza todo de inmediato.
    document.addEventListener("visibilitychange", () => {
      if (!document.hidden) { refreshStatus(); loadProducts(); loadOrders(); }
    });
  } else {
    setStat("b-model", "bad", "abierta como archivo");
    $("b-model").title = "Esta página no la sirve el backend. Ábrela en http://localhost:8080";
    const warn = el("p", "callout", "Esta página se abrió como archivo y no puede hablar con el backend. Ábrela en http://localhost:8080.");
    warn.setAttribute("role", "alert");
    $("main").prepend(warn);
    $("products").textContent = "Sin conexión con el backend.";
    $("orders").textContent = "Sin conexión con el backend.";
  }
})();
