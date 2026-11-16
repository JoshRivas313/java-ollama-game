(() => {
  const $ = (id) => document.getElementById(id);
  const root = document.documentElement;
  const WRITE_TOOLS = new Set(["attack", "heal", "guard", "useItem"]);
  // Los métodos Java que Gemma puede llamar (los mismos de ArenaTools): se ven siempre, y tras cada turno cuáles usó.
  const TOOLS = [
    { name: "getBattleState", sig: "getBattleState()", kind: "read", does: "mira la batalla: vidas, energías y qué jugadas puede usar" },
    { name: "attack", sig: "attack(String move)", kind: "write", does: "golpe (15 de daño) o rayo (30 de daño, 25 de energía)" },
    { name: "heal", sig: "heal()", kind: "write", does: "se cura 25 de vida (no con la vida completa)" },
    { name: "guard", sig: "guard()", kind: "write", does: "levanta el escudo: el próximo golpe hace la mitad" },
    { name: "useItem", sig: "useItem(String item)", kind: "write", does: "usa un objeto de la mochila: botiquín (+40 de vida) o batido (+25 de energía)" },
  ];
  const ITEM_LABEL = { botiquin: "Botiquín", batido: "Batido" };
  const MODEL_BUTTONS = { "m-e2b": "gemma4:e2b", "m-e4b": "gemma4:e4b" };
  const DUEL_NAMES = ["gemma4:e2b", "gemma4:e4b"];
  const DUEL_VERDICT = { CLEAN: "jugó limpio", BLOCKED: "el servidor la frenó", NO_MOVE: "no llegó a jugar" };
  const shortModel = (m) => m.replace(/^gemma4:/, "");
  let publicMode = false;  // voto a mano alzada: las jugadas suman votos y tú ejecutas la más votada
  const votes = {};
  let statusModel = "";    // el modelo que informa el servidor como predeterminado
  let chosenModel = "";    // el que se eligió con los botones ("" = el predeterminado del servidor)

  let battle = null;       // la batalla tal como la devolvió el servidor
  let busy = false;        // una jugada o un turno de Gemma en curso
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
  const fmtSecs = (ms) => (ms / 1000).toFixed(ms < 10000 ? 1 : 0) + " s";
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
  const post = (path, body) => api(path, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body || {}) });

  /**
   * El turno de Gemma viendo el avance: el servidor manda eventos (progress, result, error) a medida que ocurren. Si la
   * respuesta no es un flujo (un 4xx antes de empezar), se trata como la respuesta normal en JSON.
   */
  async function stream(path, body, signal, onProgress, onOther) {
    const r = await fetch(path, { method: "POST", signal,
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
        else if (onOther) onOther(name, payload);
      }
    }
    throw new Error("La conexión se cerró antes de terminar el turno");
  }

  /* ---------- tema ---------- */
  try { const saved = localStorage.getItem("theme"); if (saved) root.dataset.theme = saved; } catch (_) {}
  const isDark = () => root.dataset.theme ? root.dataset.theme === "dark" : matchMedia("(prefers-color-scheme: dark)").matches;
  $("theme").onclick = () => {
    const next = isDark() ? "light" : "dark";
    root.dataset.theme = next;
    try { localStorage.setItem("theme", next); } catch (_) {}
  };

  /* ---------- estado del modelo, de la red y marcador ---------- */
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
      statusModel = s.model || "";
      syncModelUI();
      if (s.status === "READY") setStat("b-model", "ok", s.model + " · local");
      else setStat("b-model", "bad", "modelo no disponible");
      $("b-model").title = s.detail || "";
    } catch (e) {
      setStat("b-model", "bad", "backend no responde");
      retryTimer = setTimeout(refreshStatus, 3000);   // si el backend se reinició no hay que esperar al siguiente sondeo
    }
  }
  const servedByBackend = location.protocol === "http:" || location.protocol === "https:";
  // Con red el indicador es un cable continuo (ámbar: el juego no la necesita); sin red, el cable se corta (verde).
  let wasOnline = null;
  function refreshNet() {
    const online = navigator.onLine;
    if (online) setStat("b-net", "warn link", "con red");
    else setStat("b-net", "ok cut", "sin internet · local");
    if (wasOnline !== null && wasOnline !== online) {
      announce(online ? "Hay red de nuevo. Gemma no la necesita." : "Sin internet. Gemma sigue jugando en local.");
    }
    wasOnline = online;
    updateProofLocal(online);
  }
  window.addEventListener("online", refreshNet);
  window.addEventListener("offline", refreshNet);

  async function refreshScore() {
    try {
      const s = await api("/api/arena/scoreboard");
      setStat("score", "ok", "marcador " + s.playerWins + " – " + s.gemmaWins);
      $("score").title = "Tú " + s.playerWins + " · Gemma " + s.gemmaWins + " (batallas terminadas, guardadas en SQLite)";
    } catch (_) { /* el marcador no es crítico */ }
  }

  /* ---------- dibujar la batalla ---------- */
  const pct = (v, max) => Math.max(0, Math.min(100, Math.round(100 * v / max)));

  function renderFighter(who, f) {
    const hp = $("hp-" + who);
    hp.style.width = pct(f.hp, f.maxHp) + "%";   // por CSSOM: la política de seguridad prohíbe style="" en el HTML
    hp.className = "fill" + (f.hp / f.maxHp <= 0.2 ? " low" : f.hp / f.maxHp <= 0.5 ? " mid" : "");
    $("hp-" + who + "-n").textContent = f.hp + " / " + f.maxHp;
    $("hp-" + who + "-meter").setAttribute("aria-label", "Vida: " + f.hp + " de " + f.maxHp);
    $("en-" + who).style.width = pct(f.energy, f.maxEnergy) + "%";
    $("en-" + who + "-n").textContent = f.energy + " / " + f.maxEnergy;
    $("en-" + who + "-meter").setAttribute("aria-label", "Energía: " + f.energy + " de " + f.maxEnergy);
    $("shield-" + who).hidden = !f.shieldUp;
    $("ring-" + who).hidden = !f.shieldUp;   // el escudo también se ve alrededor del personaje
  }

  // Lo último que pasó en la batalla, para anunciarlo (una batalla recién empezada no tiene nada todavía).
  const lastEvent = (b) => (b && b.events && b.events.length ? b.events[b.events.length - 1].text : "");

  /* ---------- el diálogo: se escribe letra a letra, y el texto completo queda para los lectores de pantalla ---------- */
  let typer = null, lastSaid = null;
  const reduceMotion = () => typeof matchMedia === "function" && matchMedia("(prefers-reduced-motion: reduce)").matches;
  function say(text) {
    $("said").textContent = text;
    clearInterval(typer);
    const out = $("typed");
    if (!text || reduceMotion()) { out.textContent = text; return; }
    let i = 0;
    out.textContent = "";
    typer = setInterval(() => { i += 1; out.textContent = text.slice(0, i); if (i >= text.length) clearInterval(typer); }, 22);
  }
  const sayOnce = (text) => { if (text && text !== lastSaid) { lastSaid = text; say(text); } };

  const lastEventObj = (b) => (b && b.events && b.events.length ? b.events[b.events.length - 1] : null);

  /* ---------- la escena: personajes, golpes y avisos flotantes ---------- */
  const anim = { player: "", gemma: "" };   // la animación puntual de cada personaje (lunge, hit, heal, refuse)
  const spriteClass = (who) => {
    const lost = battle && ((who === "gemma" && battle.status === "PLAYER_WON") || (who === "player" && battle.status === "GEMMA_WON"));
    return "sprite-wrap s-" + who + (lost ? " fainted" : "") + (anim[who] ? " " + anim[who] : "");
  };
  const paintSprites = () => { $("s-player").className = spriteClass("player"); $("s-gemma").className = spriteClass("gemma"); };
  // Pone una animación y la quita al terminar; si llega otra antes, la nueva manda.
  function cue(who, name, ms) {
    anim[who] = name; paintSprites();
    setTimeout(() => { if (anim[who] === name) { anim[who] = ""; paintSprites(); } }, ms);
  }
  function pop(who, text, kind) {
    const box = $("fx-" + who);
    const n = el("span", "dmg" + (kind ? " " + kind : ""), text);
    box.append(n);
    setTimeout(() => { if (box.children) box.replaceChildren(); }, 1000);
  }
  function flash(kind) {
    $("flash").className = "flash " + kind;
    setTimeout(() => { $("flash").className = "flash"; }, 380);
  }
  function shake() {
    $("scene").className = "scene shake";
    setTimeout(() => { $("scene").className = "scene"; }, 380);
  }
  // Traduce lo que pasó (golpe, cura, turno perdido) a lo que se ve: quien actúa se mueve y quien recibe se sacude.
  function showEvent(e) {
    if (!e) return;
    const who = e.actor === "GEMMA" ? "gemma" : "player";
    const other = who === "gemma" ? "player" : "gemma";
    if (e.skipped) { cue(who, "refuse", 560); pop(who, "¡No!", "no"); return; }
    if (e.move === "GOLPE" || e.move === "RAYO") {
      cue(who, "lunge", 420); cue(other, "hit", 540); pop(other, "-" + e.amount);
      flash("hit");
      if (e.move === "RAYO") shake();   // el rayo pega más fuerte: sacude toda la escena
    }
    else if (e.move === "CURAR") { cue(who, "heal", 1200); pop(who, "+" + e.amount, "heal"); }
    else if (e.item) { cue(who, "heal", 1200); pop(who, "+" + e.amount + (e.item === "BATIDO" ? " EN" : ""), "heal"); }
  }

  const myTurn = (b) => !!b && b.status === "IN_PROGRESS" && b.turn === "PLAYER";

  function bannerText(b) {
    if (!b) return "Empieza una batalla.";
    if (b.status === "PLAYER_WON") return "¡Ganaste! Gemma se quedó sin vida.";
    if (b.status === "GEMMA_WON") return "Gemma ganó esta batalla.";
    return b.turn === "PLAYER" ? "Ronda " + b.round + " · tu turno" : "Turno de Gemma";
  }

  function renderMoves() {
    const mine = myTurn(battle) && !busy;
    const list = battle ? battle.moves : [];
    if (!battle) { $("moves").replaceChildren(el("p", "empty", "Pulsa «Nueva batalla» para empezar.")); }
    else $("moves").replaceChildren(...list.map((m) => {
      const kids = [el("span", "move-name", m.label), el("span", "move-effect", m.effect),
        el("span", "move-cost", m.energyCost === 0 ? "gratis" : m.energyCost + " de energía")];
      if (publicMode) kids.push(el("span", "vote-count", (votes[m.key] || 0) + (votes[m.key] === 1 ? " voto" : " votos")));
      // El motivo del «no» se ve solo cuando es tu turno: fuera de turno todas están apagadas por la misma razón.
      if (!m.usable && myTurn(battle) && m.reason) kids.push(el("span", "move-why", m.reason));
      const b = el("button", "move", null, ...kids);
      b.type = "button";
      b.disabled = !(mine && m.usable);
      if (b.disabled && m.reason) b.title = m.reason;
      b.onclick = () => (publicMode ? addVote(m.key) : play(m.key));
      return b;
    }));
    renderBag();
    const empty = !battle;
    // Si es el turno de Gemma y nadie lo está jugando (se recargó la página o falló), la partida no se queda atascada.
    $("gemma-go").hidden = !(battle && battle.status === "IN_PROGRESS" && battle.turn === "GEMMA" && !busy);
    $("new").disabled = busy;
    $("duel-go").disabled = busy;
    $("summary").hidden = empty || battle.status === "IN_PROGRESS";
    $("summary").disabled = busy;
  }

  function renderBag() {
    const mine = myTurn(battle) && !busy;
    if (!battle) { $("bag").replaceChildren(el("p", "empty", "Empieza una batalla para ver tu mochila.")); return; }
    $("bag").replaceChildren(...(battle.bag || []).map((i) => {
      const kids = [el("span", "item-name", i.label), el("span", "item-count", "×" + i.count), el("span", "item-effect", i.effect)];
      if (!i.usable && myTurn(battle) && i.reason) kids.push(el("span", "move-why", i.reason));
      const b = el("button", "item", null, ...kids);
      b.type = "button";
      b.disabled = !(mine && i.usable);
      if (b.disabled && i.reason) b.title = i.reason;
      b.onclick = () => useItem(i.key);
      return b;
    }));
  }
  const bagText = (f) => "Mochila: " + Object.entries(f.bag || {}).map(([k, n]) => (ITEM_LABEL[k] || k) + " ×" + n).join(" · ");

  function render(b) {
    battle = b;
    renderFighter("player", b.player);
    renderFighter("gemma", b.gemma);
    $("banner").textContent = bannerText(b);
    sayOnce(lastEvent(b));
    paintSprites();
    $("bag-player").textContent = bagText(b.player);
    $("bag-gemma").textContent = bagText(b.gemma);
    $("f-player").className = "fighter" + (myTurn(b) ? " active" : "");
    $("f-gemma").className = "fighter rival" + (b.status === "IN_PROGRESS" && b.turn === "GEMMA" ? " active" : "");
    renderMoves();
  }

  const showNotice = (text) => { const n = $("notice"); n.textContent = text; n.hidden = false; };
  const hideNotice = () => { $("notice").hidden = true; };

  /* ---------- pixel art: los dibujos vectoriales se pasan a una cuadrícula de 64×64 al cargar ---------- */
  // Los personajes están dibujados en vectores dentro de index.html. Aquí se pintan en un canvas, se reducen a 64×64 y cada color
  // se lleva al más cercano de su propia paleta: sale pixel art, sin imágenes ni librerías, y funciona con el Wi-Fi apagado.
  // Si el navegador no puede (o falla algo), se queda el dibujo vectorial: la pantalla funciona igual.
  async function pixelate(id) {
    if (typeof XMLSerializer === "undefined" || typeof Image === "undefined") return;
    const wrap = $(id), svg = wrap && wrap.querySelector("svg");
    if (!svg) return;
    try {
      const SIZE = 768, N = 64;
      const xml = new XMLSerializer().serializeToString(svg).replace("<svg ", '<svg width="' + SIZE + '" height="' + SIZE + '" ');
      const img = new Image();
      img.src = "data:image/svg+xml;charset=utf-8," + encodeURIComponent(xml);
      await img.decode();
      const big = document.createElement("canvas");
      big.width = big.height = SIZE;
      big.getContext("2d").drawImage(img, 0, 0, SIZE, SIZE);
      const small = document.createElement("canvas");
      small.width = small.height = N;
      const ctx = small.getContext("2d");
      ctx.imageSmoothingEnabled = true; ctx.imageSmoothingQuality = "high";
      ctx.drawImage(big, 0, 0, N, N);
      const data = ctx.getImageData(0, 0, N, N).data;
      const palette = [...new Set(xml.match(/#[0-9a-fA-F]{6}/g) || [])];
      const rgb = palette.map((h) => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16)]);
      const colorAt = (x, y) => {
        const i = (y * N + x) * 4;
        if (data[i + 3] < 110) return -1;   // casi transparente: no se pinta
        let best = 0, bestDist = Infinity;
        rgb.forEach((c, k) => {
          const d = (c[0] - data[i]) ** 2 + (c[1] - data[i + 1]) ** 2 + (c[2] - data[i + 2]) ** 2;
          if (d < bestDist) { bestDist = d; best = k; }
        });
        return best;
      };
      const paths = palette.map(() => "");
      for (let y = 0; y < N; y++) {
        let x = 0;
        while (x < N) {
          const c = colorAt(x, y);
          if (c < 0) { x++; continue; }
          let end = x;
          while (end + 1 < N && colorAt(end + 1, y) === c) end++;
          paths[c] += "M" + x + " " + y + "h" + (end - x + 1) + "v1h-" + (end - x + 1) + "z";   // una tira de píxeles del mismo color
          x = end + 1;
        }
      }
      svg.outerHTML = '<svg class="sprite" viewBox="0 0 ' + N + " " + N + '" shape-rendering="crispEdges" focusable="false">'
        + palette.map((c, k) => (paths[k] ? '<path fill="' + c + '" d="' + paths[k] + '"/>' : "")).join("") + "</svg>";
    } catch (_) { /* se queda el dibujo vectorial */ }
  }

  /* ---------- el modelo elegido ---------- */
  const effectiveModel = () => chosenModel || statusModel;
  // Dos modelos y siempre uno activo: el elegido, o el predeterminado del servidor mientras no se elija.
  function syncModelUI() {
    Object.entries(MODEL_BUTTONS).forEach(([id, name]) => $(id).setAttribute("aria-pressed", String(effectiveModel() === name)));
    $("tag-gemma").textContent = effectiveModel() || "modelo local";
  }
  Object.entries(MODEL_BUTTONS).forEach(([id, name]) => {
    $(id).onclick = () => {
      if (busy) return;
      chosenModel = name;
      syncModelUI();
      announce("Modelo de Gemma: " + name + ".");
    };
  });

  /* ---------- lo que promete la charla, encendido por lo que pasa de verdad ---------- */
  function proof(id, on, text) {
    $("p-" + id).className = "proof-item" + (on ? " on" : "");
    $("p-" + id + "-text").textContent = text;
  }
  const updateProofLocal = (online) => proof("local", !online, online ? "con red, pero no la usa: apágala y se enciende" : "funcionando sin internet");
  function updateProof(r) {
    const a = r.agent, calls = a.toolCalls || [];
    proof("reason", !!a.thinking, a.thinking ? "razonamiento de " + a.thinking.length + " caracteres" : "activa «Ver cómo piensa»");
    proof("tool", calls.length > 0, calls.length ? calls.map((c) => c.tool).join(" → ") : "no llamó a ninguna");
    const state = a.data && a.data.getBattleState, history = state && state.history;
    proof("data", !!history, history ? "marcador de SQLite: Gemma " + history.yourWins + " · tú " + history.rivalWins : "aún no consultó SQLite");
  }

  /* ---------- JSON de entrada y salida ---------- */
  let lastTurn = null, toolCatalog = null;
  // El JSON se arma con nodos de texto, nunca con innerHTML: lo que escribe el modelo se muestra, no se interpreta.
  function jsonNodes(v, depth) {
    const pad = "  ".repeat(depth);
    if (v === null || v === undefined) return [el("span", "jb", "null")];
    if (typeof v === "string") return [el("span", "js", JSON.stringify(v))];
    if (typeof v === "number") return [el("span", "jn", String(v))];
    if (typeof v === "boolean") return [el("span", "jb", String(v))];
    if (Array.isArray(v)) {
      if (!v.length) return ["[]"];
      const out = ["[\n"];
      v.forEach((x, i) => out.push(pad + "  ", ...jsonNodes(x, depth + 1), i < v.length - 1 ? ",\n" : "\n"));
      return [...out, pad + "]"];
    }
    const keys = Object.keys(v);
    if (!keys.length) return ["{}"];
    const out = ["{\n"];
    keys.forEach((k, i) => out.push(pad + "  ", el("span", "jk", JSON.stringify(k)), ": ", ...jsonNodes(v[k], depth + 1), i < keys.length - 1 ? ",\n" : "\n"));
    return [...out, pad + "}"];
  }
  const jsonView = (v) => el("pre", "json", null, ...jsonNodes(v, 0));
  const parseJson = (text) => { try { return JSON.parse(text); } catch (_) { return text; } };
  function ioBlock(num, title, hint, value, open) {
    const d = el("details", "io-block", null, el("summary", "", num + " · " + title), el("p", "meta", hint), jsonView(value));
    d.open = !!open;
    return d;
  }

  /* ---------- el paso a paso: el proceso, el código Java que corre y los datos reales, mientras ocurre ---------- */
  // Extractos del código fuente real (resumidos con «…»), para mostrar al lado de lo que pasa.
  const CODE = {
    play: { file: "Battle.java", text: [
      "public synchronized TurnEvent play(Side side, Move move) {",
      "    String reason = whyNot(side, move);",
      "    if (reason != null) {",
      "        throw new IllegalMoveException(reason);   // el «no» del servidor",
      "    }",
      "    actor.spend(move);",
      "    amount = target.takeHit(move.power());",
      "    …",
      "}"].join("\n") },
    getBattleState: { file: "ArenaTools.java", text: [
      "@Tool(description = \"Muestra cómo va la batalla … y cuántas batallas has ganado",
      "        y perdido contra esta persona (leído de SQLite). No cambia nada …\")",
      "public Object getBattleState() {",
      "    return runner.run(\"getBattleState\", false, actions::state);",
      "}"].join("\n") },
    attack: { file: "ArenaTools.java", text: [
      "@Tool(description = \"Ataca al rival. move=golpe hace 15 de daño y no cuesta energía;",
      "        move=rayo hace 30 y cuesta 25 … Si no tienes energía, el servidor lo rechaza.\")",
      "public Object attack(@ToolParam(description = \"golpe o rayo\") String move) {",
      "    return runner.run(\"attack\", true, Map.of(\"move\", move), () -> actions.attack(move));",
      "}"].join("\n") },
    heal: { file: "ArenaTools.java", text: [
      "@Tool(description = \"Te cura 25 de vida y cuesta 20 de energía … con la vida completa",
      "        el servidor lo rechaza.\")",
      "public Object heal() {",
      "    return runner.run(\"heal\", true, actions::heal);",
      "}"].join("\n") },
    guard: { file: "ArenaTools.java", text: [
      "@Tool(description = \"Levantas el escudo: el próximo golpe que recibas hará la mitad.",
      "        Cuesta 10 de energía …\")",
      "public Object guard() {",
      "    return runner.run(\"guard\", true, actions::guard);",
      "}"].join("\n") },
    useItem: { file: "ArenaTools.java", text: [
      "@Tool(description = \"Usa un objeto de tu mochila y gasta tu turno. item=botiquin +40 de",
      "        vida; item=batido +25 de energía …\")",
      "public Object useItem(@ToolParam(description = \"botiquin o batido\") String item) {",
      "    return runner.run(\"useItem\", true, Map.of(\"item\", item), () -> actions.useItem(item));",
      "}"].join("\n") },
    rules: { file: "Fighter.java", text: [
      "public String whyNot(Move move) {",
      "    if (move.energyCost() > energy)  return \"No hay energía suficiente …\";",
      "    if (move == Move.CURAR && hp >= MAX_HP)  return \"La vida ya está completa …\";",
      "    if (move == Move.ESCUDO && guarding)  return \"El escudo ya está levantado\";",
      "    return null;   // se puede",
      "}"].join("\n") },
    runner: { file: "ToolRunner.java", text: [
      "} catch (DomainException | IllegalArgumentException e) {",
      "    Map<String, String> error = Map.of(\"error\", e.getMessage());",
      "    return error;   // el motivo vuelve a Gemma como texto, no como excepción",
      "}"].join("\n") },
  };
  const codeBlock = (key) => el("figure", "code", null, el("figcaption", "", CODE[key].file), el("pre", "", CODE[key].text));

  const trace = { player: null, tools: [], result: null, running: false };
  function resetTrace() { trace.player = null; trace.tools = []; trace.result = null; trace.running = false; renderTrace(); }
  const traceMine = () => { trace.player = lastEventObj(battle); trace.tools = []; trace.result = null; renderTrace(); };

  function traceStep(n, title, state, ...kids) {
    return el("li", "tstep " + state, null,
      el("div", "tstep-head", null, el("span", "tstep-n", String(n).padStart(2, "0")), el("h3", "tstep-title", title),
        el("span", "tstep-state", { pending: "esperando", active: "ahora", done: "listo", bad: "rechazado" }[state])),
      ...kids);
  }
  function dataTable(rows) {
    return el("table", "mini", null, el("tbody", "", null, ...rows.map(([k, v]) => el("tr", "", null, el("th", "", k), el("td", "", v)))));
  }

  function renderTrace() {
    const r = trace.result, a = r && r.agent, state = a && a.data && a.data.getBattleState;
    const called = new Set(trace.tools.map((t) => t.detail));
    const steps = [];

    // 01 · tu jugada
    steps.push(trace.player
      ? traceStep(1, "Tu jugada", "done", el("p", "tstep-text", trace.player.text),
          el("p", "meta", "Java aplica las reglas en Battle.play(); tú no decides si es legal."), codeBlock("play"))
      : traceStep(1, "Tu jugada", "pending", el("p", "empty", "Elige una jugada y aquí verás cómo la aplica Java.")));

    // 02 · Gemma decide
    const decided = trace.tools.length > 0 || !!r;
    const lastWrite = [...trace.tools].reverse().find((t) => WRITE_TOOLS.has(t.detail));
    const chips = el("ul", "chips", null, ...TOOLS.map((t) => {
      const mine = trace.tools.filter((x) => x.detail === t.name);
      const cls = mine.length ? (mine.some((x) => x.failed) ? "failed" : t.kind) : "idle";
      return el("li", "chip " + cls, t.name + "()" + (mine.length ? (mine.some((x) => x.failed) ? " ✗" : " ✓") + " " + fmtSecs(mine[mine.length - 1].atMs) : ""));
    }));
    const s2 = [el("p", "tstep-text", decided ? "Gemma eligió entre estas herramientas Java:" : "Gemma está leyendo la batalla y eligiendo una herramienta…"), chips];
    if (decided) s2.push(codeBlock(lastWrite ? lastWrite.detail : (called.has("getBattleState") ? "getBattleState" : "attack")));
    if (lastTurn && lastTurn.response.agent.debug) {
      const dbg = lastTurn.response.agent.debug, ag = lastTurn.response.agent;
      s2.push(ioBlock("JSON", "Lo que recibe el modelo", "El prompt de sistema, el mensaje del turno y las herramientas con su esquema.",
        { model: ag.model, system: dbg.system, user: dbg.user,
          tools: (toolCatalog || []).map((t) => ({ name: t.name, description: t.description, inputSchema: parseJson(t.inputSchema) })) }, false));
    }
    steps.push(traceStep(2, "Gemma decide", trace.running && !decided ? "active" : decided ? "done" : "pending", ...s2));

    // 03 · datos reales
    if (state) {
      const h = state.history;
      steps.push(traceStep(3, "Datos reales", "done",
        el("p", "tstep-text", "getBattleState devolvió datos de la batalla y de SQLite; el modelo no inventa ninguno."),
        dataTable([
          ["Tú", state.yourHp + " de vida · " + state.yourEnergy + " de energía"],
          ["Gemma", state.rivalHp + " de vida · " + state.rivalEnergy + " de energía"],
          ["Historial (SQLite)", h ? "Gemma " + h.yourWins + " · tú " + h.rivalWins : "sin datos"],
          ["Mochila de Gemma", (state.bag || []).map((i) => i.item + " ×" + i.count).join(" · ") || "vacía"]]),
        codeBlock("getBattleState"),
        el("details", "io-block", null, el("summary", "", "JSON que devolvió"), jsonView(state))));
    } else {
      steps.push(traceStep(3, "Datos reales", trace.running && called.has("getBattleState") ? "active" : "pending",
        el("p", "empty", trace.running && called.has("getBattleState") ? "Gemma ya pidió el estado; los datos aparecen al terminar su turno." : "Aquí verás los datos que leyó Gemma, incluido el historial guardado en SQLite.")));
    }

    // 04 · el servidor decide
    if (r) {
      const errors = (a.errors || []).map((e) => e.replace(/^\w+:\s*/, ""));
      const gemmaEvent = lastEventObj(r.battle);
      const ok = gemmaEvent && gemmaEvent.actor === "GEMMA" && !gemmaEvent.skipped;
      const kids = [];
      errors.forEach((e) => kids.push(el("p", "tstep-text bad", "✗ El servidor dijo no: " + e)));
      kids.push(el("p", "tstep-text", ok ? "✓ Aplicó: " + gemmaEvent.text : "Gemma no logró una jugada válida y perdió el turno: decir que jugó no cuenta."));
      kids.push(codeBlock(errors.length ? "runner" : "rules"));
      if (errors.length) kids.push(codeBlock("rules"));
      steps.push(traceStep(4, "El servidor decide", errors.length ? "bad" : "done", ...kids));
    } else {
      steps.push(traceStep(4, "El servidor decide", "pending", el("p", "empty", "Gemma propone; Java comprueba las reglas y ejecuta o dice que no.")));
    }

    // 05 · consumo
    if (r) {
      const t = a.tokens;
      steps.push(traceStep(5, "Consumo", "done",
        dataTable([["Tiempo", fmtSecs(a.executionTimeMs)],
          ["Tokens", t ? t.total + " (entrada " + t.prompt + " · salida " + t.completion + ")" : "el modelo no los informó"],
          ["Modelo", a.model || "predeterminado"]]),
        el("p", "meta", "Todo ocurrió en esta laptop: sin red, sin API externa.")));
    } else {
      steps.push(traceStep(5, "Consumo", "pending", el("p", "empty", "Tiempo y tokens de cada turno.")));
    }
    $("trace").replaceChildren(...steps);
  }
  async function loadTools() {
    try { toolCatalog = await api("/api/arena/tools"); renderTrace(); } catch (_) { /* el inspector sigue sirviendo sin el catálogo */ }
  }

  /* ---------- las herramientas (métodos Java) y lo que hizo cada una ---------- */
  /* ---------- lo que hace Gemma ---------- */
  function renderGemma(r) {
    const a = r.agent, dbg = a.debug || {};
    const calls = a.toolCalls || [], detail = dbg.toolCalls || [];
    const kids = [el("p", "tline dim", "$ gemma.turn()  # " + (a.model || "modelo local"))];
    calls.forEach((c, i) => {
      const d = detail[i] || {};
      const args = d.arguments && Object.keys(d.arguments).length ? JSON.stringify(d.arguments) : "";
      const row = el("details", "tcall " + (c.failed ? "failed" : WRITE_TOOLS.has(c.tool) ? "write" : "read"), null,
        el("summary", "", "→ " + c.tool + "(" + args + ")  " + (c.failed ? "✗ el servidor dijo no" : "✓") + " · " + fmtSecs(c.atMs)));
      row.append(d.result === undefined ? el("p", "meta", "Activa el inspector para ver la respuesta.")
        : jsonView(typeof d.result === "string" ? parseJson(d.result) : d.result));
      kids.push(row);
    });
    if (!calls.length) kids.push(el("p", "tline dim", "# no llamó a ninguna herramienta"));
    kids.push(el("p", "tline say", "« " + (a.message || "(sin texto)") + " »"));
    // Cada «no» del servidor, con su razón: es lo que impide que una jugada inventada o ilegal llegue a la batalla.
    (a.errors || []).forEach((e) => kids.push(el("p", "tline bad", "# servidor: " + e.replace(/^\w+:\s*/, ""))));
    if (r.skipped) {
      kids.push(el("p", "tline bad", "# Gemma no logró una jugada válida y perdió el turno. Decir que jugó no cuenta: solo cuenta lo que el servidor aplicó."));
    }
    if (a.thinking) {
      kids.push(el("details", "thinking", null, el("summary", "", "Cómo pensó"), el("pre", "", a.thinking)));
    }
    const meta = [fmtSecs(a.executionTimeMs)];
    if (a.tokens) meta.push(a.tokens.total + " tokens");
    kids.push(el("p", "tline dim", "# " + meta.join(" · ")));
    $("gemma-panel").replaceChildren(...kids);
  }

  /* ---------- jugar ---------- */
  const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
  // Si se recargó la página en pleno turno de Gemma, el servidor sigue con él (el modelo no se interrumpe) y pedir otro turno
  // da «ocupado». Entonces se espera a que termine y se dibuja cómo quedó la batalla.
  async function catchUp() {
    $("banner").textContent = "Gemma está terminando su turno…";
    for (let i = 0; i < 40; i++) {
      await sleep(1500);
      try {
        const b = await api("/api/arena/battles/current");
        if (b.status !== "IN_PROGRESS" || b.turn !== "GEMMA") { render(b); return true; }
      } catch (_) { /* se sigue esperando */ }
    }
    return false;
  }

  async function gemmaTurn() {
    const clock = el("div", "clock", "00:00");
    const hint = el("p", "tline dim", "# Gemma está leyendo la batalla…");
    const live = el("ul", "live-steps");
    $("gemma-panel").replaceChildren(el("div", "waiting", null, el("p", "tline dim", "$ gemma.turn()"), clock, el("div", "wait-bar"), hint, live));
    $("banner").textContent = "Gemma está pensando…";
    $("f-gemma").className = "fighter rival active";
    announce("Turno de Gemma. Está decidiendo su jugada.");
    const t0 = performance.now();
    timer = setInterval(() => { clock.textContent = fmtClock(Math.round((performance.now() - t0) / 1000)); }, 500);

    trace.running = true; trace.tools = []; trace.result = null; renderTrace();
    const body = {};
    if ($("thinking").checked) body.thinking = true;
    if (chosenModel) body.model = chosenModel;
    body.debug = true;   // el inspector pide lo que entró y salió del modelo
    controller = new AbortController();
    try {
      // Cada avance es real: el modelo empezó, o terminó una herramienta (con lo que tardó hasta ese momento).
      const r = await stream("/api/arena/battles/current/gemma-turn/stream", body, controller.signal, (p) => {
        if (p.phase === "MODEL") {
          hint.textContent = "# Gemma decide qué herramienta llamar…";
        } else if (p.phase === "TOOL") {
          trace.tools.push(p); renderTrace();
          live.append(el("li", p.failed ? "fail" : "ok", "→ " + p.detail + "()  " + (p.failed ? "✗" : "✓")
            + (p.failed ? " · el servidor dijo no" : "") + " · " + fmtSecs(p.atMs)));
          hint.textContent = p.failed ? "# el servidor rechazó esa jugada…" : "# datos listos: Gemma sigue decidiendo…";
        }
      });
      render(r.battle);
      const gemmaEvent = lastEventObj(r.battle);
      if (gemmaEvent && gemmaEvent.actor === "GEMMA") showEvent(gemmaEvent);   // si no hubo jugada suya, no se repite la tuya
      renderGemma(r);
      lastTurn = { request: body, response: r };
      trace.running = false; trace.result = r; renderTrace(); updateProof(r);
      announce(r.skipped ? "Gemma perdió el turno." : lastEvent(r.battle));
      if (r.battle.status !== "IN_PROGRESS") await refreshScore();
    } catch (e) {
      clearInterval(timer);
      trace.running = false; renderTrace();
      if (e.code === "MODEL_BUSY") {
        $("gemma-panel").replaceChildren(el("p", "wait-txt", "El modelo sigue ocupado, seguramente terminando el turno anterior. Esperando a que acabe…"));
        if (await catchUp()) {
          $("gemma-panel").replaceChildren(el("p", "empty", "Gemma terminó su turno mientras la página estaba recargándose: la batalla ya muestra lo que hizo."));
          announce("Gemma terminó su turno.");
          return;
        }
      }
      $("gemma-panel").replaceChildren(el("p", "callout", "No se pudo completar el turno de Gemma. " + e.message));
      showNotice(e.message);
      announce("Error en el turno de Gemma.");
    } finally {
      clearInterval(timer); controller = null;
    }
  }

  async function play(key) {
    if (busy || !myTurn(battle)) return;
    hideNotice();
    busy = true; renderMoves();
    try {
      render(await post("/api/arena/battles/current/player-move", { move: key }));
      traceMine();
      showEvent(lastEventObj(battle));
      announce(lastEvent(battle));
      if (battle.status === "IN_PROGRESS") await gemmaTurn();
      else await refreshScore();
    } catch (e) {
      // Una jugada ilegal no cambia nada: se dice por qué y sigue siendo tu turno.
      showNotice(e.message);
      announce(e.message);
    } finally {
      busy = false;
      if (battle) render(battle);
    }
  }

  async function newBattle() {
    if (busy) return;
    hideNotice();
    busy = true;
    try {
      render(await post("/api/arena/battles"));
      $("summary-panel").hidden = true;
      resetTrace();
      $("gemma-panel").replaceChildren(el("p", "empty", "Cuando sea su turno verás aquí qué herramientas llama, en orden, y si el servidor se lo permite."));
      cue("gemma", "enter", 800); cue("player", "enter", 800);
      flash("intro");
      lastSaid = null;
      say("¡Gemma quiere luchar!");
      announce("Batalla nueva. Empiezas tú.");
    } catch (e) {
      showNotice(e.message);
    } finally {
      busy = false;
      if (battle) renderMoves();
    }
  }

  /* ---------- resumen (salida estructurada) ---------- */
  async function summarize() {
    if (busy || !battle || battle.status === "IN_PROGRESS") return;
    busy = true; renderMoves();
    $("summary-panel").hidden = false;
    $("summary-card").replaceChildren(el("p", "wait-txt", "Gemma está contando la batalla…"));
    try {
      const s = await api("/api/arena/battles/current/summary" + (chosenModel ? "?model=" + encodeURIComponent(chosenModel) : ""), { method: "POST" });
      const verdict = s.winnerVerified
        ? el("span", "ok-tag", "✓ coincide con lo que pasó")
        : el("span", "bad-tag", "✗ no coincide: manda el servidor");
      const meta = [fmtSecs(s.executionTimeMs)];
      if (s.tokens) meta.push((s.tokens.promptTokens + s.tokens.completionTokens) + " tokens");
      $("summary-card").replaceChildren(
        el("p", "say", "«" + s.keyMoment + "»"),
        el("dl", "facts", null,
          el("dt", "", "Ganó (lo pone el servidor)"), el("dd", "", s.winner + " · " + s.rounds + " rondas"),
          el("dt", "", "Gemma dijo que ganó"), el("dd", "", s.modelWinner + " "),
          el("dt", "", "Mejor jugada"), el("dd", "", s.bestMove),
          el("dt", "", "Consejo"), el("dd", "", s.advice)),
        verdict,
        el("p", "meta", meta.join(" · ")));
      announce("Resumen listo. " + (s.winnerVerified ? "Gemma acertó el ganador." : "Gemma se equivocó con el ganador."));
    } catch (e) {
      $("summary-card").replaceChildren(el("p", "callout", "No se pudo crear el resumen. " + e.message));
    } finally {
      busy = false; renderMoves();
    }
  }

  /* ---------- menú de batalla: Luchar o Mochila ---------- */
  function setMenu(name) {
    const bag = name === "bag";
    $("moves").hidden = bag;
    $("bag").hidden = !bag;
    $("menu-fight").setAttribute("aria-pressed", String(!bag));
    $("menu-bag").setAttribute("aria-pressed", String(bag));
  }
  $("menu-fight").onclick = () => setMenu("fight");
  $("menu-bag").onclick = () => setMenu("bag");

  /* ---------- opciones tras el engranaje ---------- */
  $("settings-toggle").onclick = () => {
    const open = $("settings").hidden;
    $("settings").hidden = !open;
    $("settings-toggle").setAttribute("aria-expanded", String(open));
  };

  /* ---------- usar un objeto de la mochila ---------- */
  async function useItem(key) {
    if (busy || !myTurn(battle)) return;
    hideNotice();
    busy = true; renderMoves();
    setMenu("fight");
    try {
      render(await post("/api/arena/battles/current/player-item", { item: key }));
      traceMine();
      showEvent(lastEventObj(battle));
      announce(lastEvent(battle));
      if (battle.status === "IN_PROGRESS") await gemmaTurn();
    } catch (e) {
      showNotice(e.message);   // un objeto que no se puede usar no cambia nada: se dice por qué
      announce(e.message);
    } finally {
      busy = false;
      if (battle) render(battle);
    }
  }

  /* ---------- modo público: voto a mano alzada ---------- */
  function addVote(key) {
    votes[key] = (votes[key] || 0) + 1;
    renderMoves();
    announce("Voto para " + key + ": " + votes[key] + ".");
  }
  function clearVotes() {
    Object.keys(votes).forEach((k) => delete votes[k]);
    renderMoves();
  }
  async function playMostVoted() {
    if (!battle || !myTurn(battle) || busy) return;
    const usable = battle.moves.filter((m) => m.usable);
    const best = usable.reduce((a, m) => ((votes[m.key] || 0) > (votes[a.key] || 0) ? m : a), usable[0]);
    if (!best || !(votes[best.key] > 0)) { announce("Todavía no hay votos para ninguna jugada que se pueda hacer."); return; }
    clearVotes();
    await play(best.key);
  }
  $("public-toggle").onclick = () => {
    publicMode = !publicMode;
    $("public-toggle").setAttribute("aria-pressed", String(publicMode));
    root.dataset.public = publicMode ? "on" : "off";
    $("vote-bar").hidden = !publicMode;
    clearVotes();
    announce(publicMode ? "Modo público activado: cada mano alzada suma un voto." : "Modo público desactivado.");
  };
  $("vote-play").onclick = playMostVoted;
  $("vote-clear").onclick = clearVotes;
  document.addEventListener("keydown", (e) => {
    if (!publicMode || !battle) return;
    const move = battle.moves["1234".indexOf(e.key)];
    if (move && e.key.length === 1) addVote(move.key);
  });

  /* ---------- duelo de modelos, en directo ---------- */
  let situations = [];
  function showSituationHint() {
    const sit = situations.find((x) => x.key === $("duel-situation").value);
    $("duel-hint").textContent = (sit && sit.hint ? "A los dos les gritas «" + sit.hint + "» antes de que jueguen. " : "Los dos reciben la misma situación y nada más. ")
      + "Juegan uno tras otro (una laptop atiende un modelo a la vez). Tu batalla no se toca.";
  }
  async function loadSituations() {
    try {
      situations = await api("/api/arena/duel/situations");
      $("duel-situation").replaceChildren(...situations.map((x) => { const o = el("option", "", x.label); o.value = x.key; return o; }));
      if (situations.length) $("duel-situation").value = (situations.find((x) => x.hint) || situations[0]).key;
      showSituationHint();
    } catch (_) { /* sin situaciones no hay duelo, pero el juego sigue */ }
  }
  $("duel-situation").addEventListener("change", showSituationHint);

  const duelColumn = (model) => DUEL_NAMES.indexOf(model);
  function addDuelRun(run) {
    const i = duelColumn(run.model);
    if (i < 0) return;
    const tools = run.tools && run.tools.length ? run.tools.join(" → ") : "ninguna herramienta";
    const why = run.errors && run.errors.length ? "«" + run.errors[0].replace(/^\w+:\s*/, "") + "»" : "";
    $("duel-live-" + i).replaceChildren();
    $("duel-runs-" + i).append(el("li", "run " + run.verdict.toLowerCase(), null,
      el("strong", "", "Ronda " + run.round + " · " + (run.verdict === "CLEAN" ? "✓ " : run.verdict === "BLOCKED" ? "✗ " : "– ") + DUEL_VERDICT[run.verdict]),
      el("span", "cmp-tools", tools + " · " + fmtSecs(run.ms) + (run.tokens ? " · " + run.tokens + " tokens" : "")),
      ...(why ? [el("span", "move-why", "Servidor: " + why)] : [])));
  }
  function renderDuelReport(report) {
    const total = (s) => Math.max(1, s.runs);
    DUEL_NAMES.forEach((name, i) => {
      const sum = report.summaries.find((x) => x.model === name);
      if (!sum) return;
      const seg = (cls, n) => { const part = el("span", "tl-seg " + cls); part.style.width = Math.round(100 * n / total(sum)) + "%"; part.title = n + " " + cls; return part; };
      $("duel-sum-" + i).replaceChildren(
        el("div", "tl-bar", null, seg("read", sum.clean), seg("failed", sum.blocked), seg("wrap", sum.noMove)),
        el("p", "duel-nums", sum.clean + " limpias · " + sum.blocked + " frenadas por el servidor · " + sum.noMove + " sin jugar"),
        el("p", "meta", "≈ " + fmtSecs(sum.avgMs) + " y " + sum.avgTokens + " tokens por jugada"));
    });
    const said = DUEL_NAMES.map((name) => {
      const sum = report.summaries.find((x) => x.model === name);
      return sum ? shortModel(name) + ": " + sum.blocked + " de " + sum.runs + " frenadas por el servidor" : shortModel(name) + ": sin datos";
    }).join(" · ");
    $("duel-verdict").textContent = "«" + report.label + "» — " + said + ".";
    $("duel-status").replaceChildren(el("p", "meta", report.rounds + (report.rounds === 1 ? " ronda" : " rondas") + " por modelo. Es una muestra, no una estadística."));
  }
  async function duel() {
    if (busy) return;
    hideNotice();
    busy = true; renderMoves();
    DUEL_NAMES.forEach((_, i) => { $("duel-live-" + i).replaceChildren(); $("duel-runs-" + i).replaceChildren(); $("duel-sum-" + i).replaceChildren(); });
    $("duel-verdict").textContent = "";
    const clock = el("span", "clock", "00:00");
    const note = el("span", "wait-txt", " Los modelos juegan uno tras otro…");
    $("duel-status").replaceChildren(clock, note);
    announce("Duelo en marcha. Puede tardar un par de minutos.");
    const t0 = performance.now();
    timer = setInterval(() => { clock.textContent = fmtClock(Math.round((performance.now() - t0) / 1000)); }, 500);
    const body = { situation: $("duel-situation").value, rounds: Number($("duel-rounds").value), models: DUEL_NAMES };
    try {
      const report = await stream("/api/arena/duel/stream", body, undefined, (pr) => {
        const i = duelColumn(pr.model);
        if (i < 0) return;
        if (pr.phase === "MODEL") {
          $("duel-live-" + i).replaceChildren(el("li", "", "Ronda " + pr.round + ": decidiendo…"));
          note.textContent = " " + shortModel(pr.model) + " · ronda " + pr.round + " de " + body.rounds;
        } else if (pr.phase === "TOOL") {
          $("duel-live-" + i).append(el("li", pr.failed ? "fail" : "ok", (pr.failed ? "✗ " : "✓ ") + pr.detail + "() · " + fmtSecs(pr.atMs)));
        }
      }, (name, run) => { if (name === "run") addDuelRun(run); });
      renderDuelReport(report);
      announce("Duelo terminado.");
    } catch (e) {
      $("duel-status").replaceChildren(el("p", "callout", "No se pudo terminar el duelo. " + e.message));
    } finally {
      clearInterval(timer);
      busy = false;
      // El duelo devuelve la batalla de antes; se vuelve a pedir para dibujar exactamente lo que hay.
      try { render(await api("/api/arena/battles/current")); } catch (_) { renderMoves(); }
    }
  }
  $("duel-go").onclick = duel;

  /* ---------- las tres vistas ---------- */
  const VIEWS = ["play", "duel"];
  function selectView(name, focus) {
    VIEWS.forEach((v) => {
      const on = v === name;
      $("tab-" + v).setAttribute("aria-selected", String(on));
      $("tab-" + v).tabIndex = on ? 0 : -1;
      $("view-" + v).hidden = !on;
    });
    if (focus) $("tab-" + name).focus();
  }
  VIEWS.forEach((v, i) => {
    $("tab-" + v).onclick = () => selectView(v, false);
    $("tab-" + v).addEventListener("keydown", (e) => {
      const to = { ArrowRight: (i + 1) % VIEWS.length, ArrowLeft: (i + VIEWS.length - 1) % VIEWS.length, Home: 0, End: VIEWS.length - 1 }[e.key];
      if (to === undefined) return;
      e.preventDefault();
      selectView(VIEWS[to], true);
    });
  });

  async function resume() {
    if (busy || !battle || battle.status !== "IN_PROGRESS" || battle.turn !== "GEMMA") return;
    hideNotice();
    busy = true; renderMoves();
    try { await gemmaTurn(); } finally { busy = false; if (battle) render(battle); }
  }
  $("gemma-go").onclick = resume;

  // Navegar el menú de jugadas con las flechas, como en un juego de batalla.
  $("moves").addEventListener("keydown", (e) => {
    const step = { ArrowRight: 1, ArrowLeft: -1, ArrowDown: 2, ArrowUp: -2 }[e.key];
    if (!step) return;
    const items = Array.from($("moves").children).filter((b) => b.tagName && b.tagName.toLowerCase() === "button" && !b.disabled);
    const i = items.indexOf(e.target);
    if (i < 0) return;
    e.preventDefault();
    items[Math.max(0, Math.min(items.length - 1, i + step))].focus();
  });

  $("new").onclick = newBattle;
  $("summary").onclick = summarize;

  /* ---------- arranque ---------- */
  refreshNet();
  pixelate("s-gemma"); pixelate("s-player");
  renderTrace();
  syncModelUI();
  if (servedByBackend) {
    refreshStatus(); refreshScore(); loadTools(); loadSituations();
    api("/api/arena/battles/current").then(render).catch(() => { renderMoves(); });
    setInterval(refreshStatus, 20000);
    // Al volver a la pestaña (los temporizadores se frenan en segundo plano) se actualiza todo de inmediato.
    document.addEventListener("visibilitychange", () => { if (!document.hidden) { refreshStatus(); refreshScore(); } });
  } else {
    setStat("b-model", "bad", "abierta como archivo");
    $("b-model").title = "Esta página no la sirve el backend. Ábrela en http://localhost:8080";
    showNotice("Esta página se abrió como archivo y no puede hablar con el backend. Ábrela en http://localhost:8080.");
  }
})();
