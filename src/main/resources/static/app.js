(() => {
  const $ = (id) => document.getElementById(id);
  const root = document.documentElement;
  const WRITE_TOOLS = new Set(["attack", "heal", "guard"]);
  const TOOL_HINT = { getBattleState: "mira la batalla", attack: "ataca", heal: "se cura", guard: "levanta el escudo" };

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
  async function stream(path, body, signal, onProgress) {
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
    hp.className = "fill" + (f.hp / f.maxHp <= 0.3 ? " low" : "");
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
  // Traduce lo que pasó (golpe, cura, turno perdido) a lo que se ve: quien actúa se mueve y quien recibe se sacude.
  function showEvent(e) {
    if (!e) return;
    const who = e.actor === "GEMMA" ? "gemma" : "player";
    const other = who === "gemma" ? "player" : "gemma";
    if (e.skipped) { cue(who, "refuse", 560); pop(who, "¡No!", "no"); return; }
    if (e.move === "GOLPE" || e.move === "RAYO") { cue(who, "lunge", 420); cue(other, "hit", 540); pop(other, "-" + e.amount); }
    else if (e.move === "CURAR") { cue(who, "heal", 1200); pop(who, "+" + e.amount, "heal"); }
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
      // El motivo del «no» se ve solo cuando es tu turno: fuera de turno todas están apagadas por la misma razón.
      if (!m.usable && myTurn(battle) && m.reason) kids.push(el("span", "move-why", m.reason));
      const b = el("button", "move", null, ...kids);
      b.type = "button";
      b.disabled = !(mine && m.usable);
      if (b.disabled && m.reason) b.title = m.reason;
      b.onclick = () => play(m.key);
      return b;
    }));
    const empty = !battle;
    $("new").disabled = busy;
    $("summary").hidden = empty || battle.status === "IN_PROGRESS";
    $("summary").disabled = busy;
  }

  function renderEvents() {
    const events = battle ? battle.events : [];
    if (!events.length) { $("events").replaceChildren(el("li", "empty", "Todavía no hay jugadas.")); return; }
    $("events").replaceChildren(...events.map((e) =>
      el("li", (e.actor === "GEMMA" ? "gemma" : "you") + (e.skipped ? " skipped" : ""), e.text)));
  }

  function render(b) {
    battle = b;
    renderFighter("player", b.player);
    renderFighter("gemma", b.gemma);
    $("banner").textContent = bannerText(b);
    $("said").textContent = lastEvent(b);
    paintSprites();
    $("f-player").className = "fighter" + (myTurn(b) ? " active" : "");
    $("f-gemma").className = "fighter rival" + (b.status === "IN_PROGRESS" && b.turn === "GEMMA" ? " active" : "");
    renderMoves();
    renderEvents();
  }

  const showNotice = (text) => { const n = $("notice"); n.textContent = text; n.hidden = false; };
  const hideNotice = () => { $("notice").hidden = true; };

  /* ---------- lo que hace Gemma ---------- */
  function renderGemma(r) {
    const a = r.agent;
    const kids = [el("p", "say", "«" + (a.message || "(sin texto)") + "»")];

    const calls = a.toolCalls || [];
    if (calls.length) {
      kids.push(el("ul", "chips", null, ...calls.map((c) =>
        el("li", "chip " + (WRITE_TOOLS.has(c.tool) ? "write" : "read") + (c.failed ? " failed" : ""),
          c.tool + "()" + (c.failed ? " ✗" : " ✓")))));
    } else {
      kids.push(el("p", "meta", "No llamó a ninguna herramienta."));
    }
    // Cada «no» del servidor, con su razón: es lo que impide que una jugada inventada o ilegal llegue a la batalla.
    (a.errors || []).forEach((e) => kids.push(el("p", "callout", "El servidor dijo no: " + e.replace(/^\w+:\s*/, ""))));
    if (r.skipped) {
      kids.push(el("p", "callout", "Gemma no logró hacer ninguna jugada válida y perdió el turno. "
        + "Decir que jugó no cuenta: solo cuenta lo que el servidor aplicó."));
    }
    if (a.thinking) {
      kids.push(el("details", "thinking", null, el("summary", "", "Cómo pensó"), el("pre", "", a.thinking)));
    }
    const meta = [fmtSecs(a.executionTimeMs)];
    if (a.tokens) meta.push(a.tokens.total + " tokens");
    if (a.model) meta.push(a.model);
    kids.push(el("p", "meta", meta.join(" · ")));
    $("gemma-panel").replaceChildren(...kids);
  }

  /* ---------- jugar ---------- */
  async function gemmaTurn() {
    const clock = el("div", "clock", "00:00");
    const hint = el("p", "wait-txt", "Gemma está leyendo la batalla…");
    const live = el("ul", "live-steps");
    $("gemma-panel").replaceChildren(el("div", "waiting", null, clock, el("div", "wait-bar"), hint, live));
    $("banner").textContent = "Gemma está pensando…";
    $("f-gemma").className = "fighter rival active";
    announce("Turno de Gemma. Está decidiendo su jugada.");
    const t0 = performance.now();
    timer = setInterval(() => { clock.textContent = fmtClock(Math.round((performance.now() - t0) / 1000)); }, 500);

    const body = {};
    const message = $("hint").value.trim();
    if (message) body.message = message;
    if ($("thinking").checked) body.thinking = true;
    const model = $("model").value.trim();
    if (model) body.model = model;
    controller = new AbortController();
    try {
      // Cada avance es real: el modelo empezó, o terminó una herramienta (con lo que tardó hasta ese momento).
      const r = await stream("/api/arena/battles/current/gemma-turn/stream", body, controller.signal, (p) => {
        if (p.phase === "MODEL") {
          hint.textContent = "Gemma decide qué herramienta llamar…";
        } else if (p.phase === "TOOL") {
          live.append(el("li", p.failed ? "fail" : "ok", (p.failed ? "✗ " : "✓ ") + p.detail + "()"
            + (p.failed ? " · el servidor dijo no" : "") + " · " + fmtSecs(p.atMs)));
          hint.textContent = p.failed ? "El servidor rechazó esa jugada…" : "Datos listos: Gemma sigue decidiendo…";
        }
      });
      render(r.battle);
      const gemmaEvent = lastEventObj(r.battle);
      if (gemmaEvent && gemmaEvent.actor === "GEMMA") showEvent(gemmaEvent);   // si no hubo jugada suya, no se repite la tuya
      renderGemma(r);
      $("hint").value = "";
      announce(r.skipped ? "Gemma perdió el turno." : lastEvent(r.battle));
      if (r.battle.status !== "IN_PROGRESS") await refreshScore();
    } catch (e) {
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
      $("gemma-panel").replaceChildren(el("p", "empty", "Cuando sea su turno verás aquí qué herramientas llama, en orden, y si el servidor se lo permite."));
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
      const model = $("model").value.trim();
      const s = await api("/api/arena/battles/current/summary" + (model ? "?model=" + encodeURIComponent(model) : ""), { method: "POST" });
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

  $("new").onclick = newBattle;
  $("summary").onclick = summarize;

  /* ---------- arranque ---------- */
  refreshNet();
  if (servedByBackend) {
    refreshStatus(); refreshScore();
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
