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
  const MOVE_LABEL = { "attack(golpe)": "Golpe", "attack(rayo)": "Rayo", "heal": "Curar", "guard": "Escudo", "useItem(batido)": "Batido", "useItem(botiquin)": "Botiquín" };
  const DUEL_VERDICT = { CLEAN: "jugó limpio", BLOCKED: "el servidor la frenó", NO_MOVE: "no llegó a jugar" };
  const shortModel = (m) => m.replace(/^gemma4:/, "");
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
    if (online) setStat("b-net", "warn link", "con red (Gemma no la usa)");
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
      setStat("score", "ok", "Tú " + s.playerWins + " – " + s.gemmaWins + " Gemma");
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
  /* ---------- sonido: efectos cortos generados en el navegador (sin archivos) ---------- */
  let soundOn = true, audio = null;
  try { soundOn = localStorage.getItem("arena.sound") !== "off"; } catch (_) {}
  function tone(freq, to, dur, type, vol, delay) {
    const t0 = audio.currentTime + (delay || 0);
    const osc = audio.createOscillator(), gain = audio.createGain();
    osc.type = type; osc.frequency.setValueAtTime(freq, t0); osc.frequency.exponentialRampToValueAtTime(to, t0 + dur);
    gain.gain.setValueAtTime(vol, t0); gain.gain.exponentialRampToValueAtTime(0.0001, t0 + dur);
    osc.connect(gain); gain.connect(audio.destination); osc.start(t0); osc.stop(t0 + dur + 0.02);
  }
  const SOUNDS = {
    hit: () => tone(220, 80, 0.14, "square", 0.05),
    ray: () => { tone(1000, 120, 0.32, "sawtooth", 0.045); tone(90, 60, 0.3, "square", 0.05, 0.05); },
    heal: () => { tone(520, 700, 0.12, "sine", 0.06); tone(700, 1040, 0.16, "sine", 0.06, 0.1); },
    shield: () => tone(300, 360, 0.16, "triangle", 0.06),
    no: () => tone(200, 110, 0.22, "sawtooth", 0.04),
    weather: () => tone(180, 360, 0.5, "sine", 0.05),
    win: () => [523, 659, 784, 1046].forEach((f, i) => tone(f, f * 1.01, 0.18, "square", 0.045, i * 0.14)),
    lose: () => [392, 330, 262, 196].forEach((f, i) => tone(f, f * 0.98, 0.22, "triangle", 0.06, i * 0.18)),
  };
  function sfx(kind) {
    if (!soundOn || typeof AudioContext === "undefined") return;
    try { audio = audio || new AudioContext(); if (audio.state === "suspended") audio.resume(); SOUNDS[kind] && SOUNDS[kind](); } catch (_) { /* sin audio: el juego sigue igual */ }
  }
  $("sound").checked = soundOn;
  $("sound").onchange = () => {
    soundOn = $("sound").checked;
    try { localStorage.setItem("arena.sound", soundOn ? "on" : "off"); } catch (_) {}
    if (soundOn) sfx("heal");
  };

  /* ---------- partículas: chispas pixeladas que salen de quien recibe el golpe ---------- */
  const POS = { gemma: [74, 30], player: [24, 62] };
  function burst(who, kind) {
    const box = $("particles");
    const [x, y] = POS[who], n = kind === "ray" ? 16 : 9;
    for (let i = 0; i < n; i++) {
      const p = el("span", "pt " + kind);
      const angle = (Math.PI * 2 * i) / n + Math.random() * 0.5, dist = (kind === "ray" ? 70 : 46) + Math.random() * 30;
      p.style.left = x + "%"; p.style.top = y + "%";
      p.style.setProperty("--dx", Math.round(Math.cos(angle) * dist) + "px");
      p.style.setProperty("--dy", Math.round(Math.sin(angle) * dist * (kind === "heal" ? -1 : 1)) + "px");
      box.append(p);
    }
    setTimeout(() => { if (box.children) box.replaceChildren(); }, 900);
  }

  /* ---------- clima: lo decide el servidor y cambia las reglas ---------- */
  let lastWeather = null;
  function renderWeather(w) {
    if (!w) return;
    const tag = $("weather");
    tag.hidden = w.key === "despejado";
    tag.textContent = w.label + " · " + w.effect;
    tag.className = "weather-tag wx-" + w.key;
    $("weather-fx").className = "wx wx-" + w.key;
    if (lastWeather && lastWeather !== w.key) {
      announce("Cambió el clima: " + w.label + ". " + w.effect + ".");
      sfx("weather");
      flash("intro");
    }
    lastWeather = w.key;
  }

  /* ---------- lo que dice Gemma, como un globo de diálogo ---------- */
  let bubbleTimer = 0;
  function showBubble(text) {
    if (!text) return;
    $("bubble-text").textContent = "«" + text + "»";
    $("bubble").hidden = false;
    clearTimeout(bubbleTimer);
    bubbleTimer = setTimeout(() => { $("bubble").hidden = true; }, 12000);
  }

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
    if (e.skipped) { cue(who, "refuse", 560); pop(who, "¡No!", "no"); sfx("no"); return; }
    if (e.move === "GOLPE" || e.move === "RAYO") {
      cue(who, "lunge", 420); cue(other, "hit", 540); pop(other, "-" + e.amount);
      flash("hit");
      burst(other, e.move === "RAYO" ? "ray" : "hit");
      sfx(e.move === "RAYO" ? "ray" : "hit");
      if (e.move === "RAYO") shake();   // el rayo pega más fuerte: sacude toda la escena
    }
    else if (e.move === "CURAR") { cue(who, "heal", 1200); pop(who, "+" + e.amount, "heal"); burst(who, "heal"); sfx("heal"); }
    else if (e.move === "ESCUDO") sfx("shield");
    else if (e.item) { cue(who, "heal", 1200); pop(who, "+" + e.amount + (e.item === "BATIDO" ? " EN" : ""), "heal"); burst(who, "heal"); sfx("heal"); }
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
    renderBag();
    const empty = !battle;
    // Si es el turno de Gemma y nadie lo está jugando (se recargó la página o falló), la partida no se queda atascada.
    $("gemma-go").hidden = !(battle && battle.status === "IN_PROGRESS" && battle.turn === "GEMMA" && !busy);
    $("new").disabled = busy;
    $("duel-go").disabled = busy;
    $("race-go").disabled = busy;
    $("react-go").disabled = busy;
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
    const prev = battle ? battle.status : null;
    battle = b;
    renderWeather(b.weather);
    renderFighter("player", b.player);
    renderFighter("gemma", b.gemma);
    $("banner").textContent = bannerText(b);
    sayOnce(lastEvent(b));
    paintSprites();
    $("bag-player").textContent = bagText(b.player);
    $("bag-gemma").textContent = bagText(b.gemma);
    if (prev === "IN_PROGRESS" && b.status !== "IN_PROGRESS") sfx(b.status === "PLAYER_WON" ? "win" : "lose");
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
  async function pixelate(id, sel) {
    if (typeof XMLSerializer === "undefined" || typeof Image === "undefined") return;
    const wrap = $(id), svg = wrap && wrap.querySelector(sel || "svg");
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
      const cls = svg.getAttribute("class") || "sprite";
      svg.outerHTML = '<svg class="' + cls + '" viewBox="0 0 ' + N + " " + N + '" shape-rendering="crispEdges" focusable="false">'
        + palette.map((c, k) => (paths[k] ? '<path fill="' + c + '" d="' + paths[k] + '"/>' : "")).join("") + "</svg>";
    } catch (_) { /* se queda el dibujo vectorial */ }
  }

  /* ---------- el modelo elegido ---------- */
  const effectiveModel = () => chosenModel || statusModel;
  // Dos modelos y siempre uno activo: el elegido, o el predeterminado del servidor mientras no se elija.
  function syncModelUI() {
    Object.entries(MODEL_BUTTONS).forEach(([id, name]) => $(id).setAttribute("aria-pressed", String(effectiveModel() === name)));
    $("tag-gemma").textContent = effectiveModel() || "modelo local";
    $("s-gemma").dataset.model = (effectiveModel() || "").includes("e4b") ? "e4b" : "e2b";
  }
  Object.entries(MODEL_BUTTONS).forEach(([id, name]) => {
    $(id).onclick = () => {
      if (busy) return;
      chosenModel = name;
      syncModelUI();
      announce("Modelo de Gemma: " + name + ".");
    };
  });

  /* ---------- JSON de entrada y salida ---------- */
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
  /* ---------- lo que hace Gemma ---------- */
  function renderGemma(r) {
    const a = r.agent, dbg = a.debug || {};
    const calls = a.toolCalls || [], detail = dbg.toolCalls || [];
    const kids = [el("p", "tline dim", "$ gemma.turn()  # " + (a.model || "modelo local") + " · " + fmtSecs(a.executionTimeMs) + (a.tokens ? " · " + a.tokens.total + " tokens" : ""))];
    calls.forEach((c, i) => {
      const d = detail[i] || {};
      const result = d.result === undefined ? undefined : (typeof d.result === "string" ? parseJson(d.result) : d.result);
      const row = el("details", "tcall " + (c.failed ? "failed" : WRITE_TOOLS.has(c.tool) ? "write" : "read"), null,
        el("summary", "", "→ " + c.tool + "()  " + (c.failed ? "✗ el servidor dijo no" : "✓") + " · " + fmtSecs(c.atMs)),
        el("p", "io-label", "entrada"), jsonView(d.arguments || {}),
        el("p", "io-label", "salida"), result === undefined ? el("p", "meta", "(sin detalle)") : jsonView(result));
      row.open = true;
      kids.push(row);
    });
    if (!calls.length) kids.push(el("p", "tline dim", "# no llamó a ningún método"));
    if (a.thinking) {
      kids.push(el("details", "thinking", null, el("summary", "", "Cómo pensó"), el("pre", "", a.thinking)));
    }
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

    const body = {};
    if ($("thinking").checked) body.thinking = true;
    if (chosenModel) body.model = chosenModel;
    if (avatar && avatar.text) body.message = "Tu rival se ve así: " + avatar.text + ".";
    body.debug = true;   // el inspector pide lo que entró y salió del modelo
    controller = new AbortController();
    try {
      // Cada avance es real: el modelo empezó, o terminó una herramienta (con lo que tardó hasta ese momento).
      const r = await stream("/api/arena/battles/current/gemma-turn/stream", body, controller.signal, (p) => {
        if (p.phase === "MODEL") {
          hint.textContent = "# Gemma decide qué herramienta llamar…";
        } else if (p.phase === "TOOL") {
          live.append(el("li", p.failed ? "fail" : "ok", "→ " + p.detail + "()  " + (p.failed ? "✗" : "✓")
            + (p.failed ? " · el servidor dijo no" : "") + " · " + fmtSecs(p.atMs)));
          hint.textContent = p.failed ? "# el servidor rechazó esa jugada…" : "# datos listos: Gemma sigue decidiendo…";
        }
      });
      render(r.battle);
      const gemmaEvent = lastEventObj(r.battle);
      if (gemmaEvent && gemmaEvent.actor === "GEMMA") showEvent(gemmaEvent);   // si no hubo jugada suya, no se repite la tuya
      renderGemma(r);
            showBubble(r.agent.message);
      announce(r.skipped ? "Gemma perdió el turno." : lastEvent(r.battle));
      if (r.battle.status !== "IN_PROGRESS") await refreshScore();
    } catch (e) {
      clearInterval(timer);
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
      lastWeather = null;
      $("bubble").hidden = true;
      render(await post("/api/arena/battles"));
      $("summary-panel").hidden = true;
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

  /* ---------- el avatar: la persona describe a su luchador y Gemma lo dibuja (SVG → pixel art) ---------- */
  const AVATAR_KEY = "arena.avatar", AVATAR_SKIP = "arena.avatar.skip";
  const AVATAR_PROMPT = "Personaje de videojuego de batalla, de frente y centrado, cuerpo entero, colores vivos y silueta clara: ";
  // Lo guardado solo se acepta si tiene exactamente la forma que genera esta página: un SVG de tiras de píxeles de colores hex.
  const SAFE_SPRITE = /^<svg class="sprite" viewBox="0 0 64 64" shape-rendering="crispEdges" focusable="false">(<path fill="#[0-9a-fA-F]{6}" d="[MhvzZ0-9 -]*"\/>)+<\/svg>$/;
  let avatar = null;   // { text, markup }
  try { const saved = JSON.parse(localStorage.getItem(AVATAR_KEY) || "null"); if (saved && SAFE_SPRITE.test(saved.markup)) avatar = saved; } catch (_) {}

  function paintAvatar(markup) {
    const wrap = $("s-player"), svg = wrap && wrap.querySelector && wrap.querySelector("svg, img");
    if (svg && SAFE_SPRITE.test(markup)) svg.outerHTML = markup;
  }
  // Convierte el SVG que dibujó el modelo en pixel art de 64×64 con una paleta propia de hasta 14 colores.
  async function pixelArt(svgText) {
    if (typeof Image === "undefined" || typeof document.createElement("canvas").getContext !== "function") return null;
    try {
      const SIZE = 512, N = 64;
      const img = new Image();
      img.src = "data:image/svg+xml;charset=utf-8," + encodeURIComponent(svgText);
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
      // Los modelos casi siempre dibujan un fondo liso: si las cuatro esquinas son del mismo color, lo que se parece a ese color y toca
      // el borde se vuelve transparente, para que el luchador quede recortado sobre la escena.
      const at = (x, y) => (y * N + x) * 4;
      const corner = [[0, 0], [N - 1, 0], [0, N - 1], [N - 1, N - 1]].map(([x, y]) => at(x, y));
      const near = (i, j, tol) => Math.abs(data[i] - data[j]) <= tol && Math.abs(data[i + 1] - data[j + 1]) <= tol && Math.abs(data[i + 2] - data[j + 2]) <= tol;
      if (corner.every((i) => data[i + 3] >= 110 && near(i, corner[0], 40))) {
        const ref = corner[0], seen = new Uint8Array(N * N), stack = [];
        for (let k = 0; k < N; k++) stack.push([k, 0], [k, N - 1], [0, k], [N - 1, k]);
        while (stack.length) {
          const [x, y] = stack.pop();
          if (x < 0 || y < 0 || x >= N || y >= N || seen[y * N + x]) continue;
          seen[y * N + x] = 1;
          const i = at(x, y);
          if (data[i + 3] >= 110 && !near(i, ref, 56)) continue;
          data[i + 3] = 0;
          stack.push([x + 1, y], [x - 1, y], [x, y + 1], [x, y - 1]);
        }
      }
      const q = (v) => Math.min(255, Math.round(v / 40) * 40);   // 7 niveles por canal: agrupa tonos parecidos
      const key = (i) => q(data[i]) * 65536 + q(data[i + 1]) * 256 + q(data[i + 2]);
      const counts = new Map();
      for (let i = 0; i < data.length; i += 4) if (data[i + 3] >= 110) counts.set(key(i), (counts.get(key(i)) || 0) + 1);
      const palette = [...counts.entries()].sort((a, b) => b[1] - a[1]).slice(0, 14).map(([k]) => k);
      if (!palette.length) return null;
      const rgb = palette.map((k) => [Math.floor(k / 65536), Math.floor(k / 256) % 256, k % 256]);
      const colorAt = (x, y) => {
        const i = (y * N + x) * 4;
        if (data[i + 3] < 110) return -1;
        let best = 0, bestDist = Infinity;
        rgb.forEach((col, n) => { const d = (col[0] - data[i]) ** 2 + (col[1] - data[i + 1]) ** 2 + (col[2] - data[i + 2]) ** 2; if (d < bestDist) { bestDist = d; best = n; } });
        return best;
      };
      const paths = palette.map(() => "");
      for (let y = 0; y < N; y++) {
        let x = 0;
        while (x < N) {
          const col = colorAt(x, y);
          if (col < 0) { x++; continue; }
          let end = x;
          while (end + 1 < N && colorAt(end + 1, y) === col) end++;
          paths[col] += "M" + x + " " + y + "h" + (end - x + 1) + "v1h-" + (end - x + 1) + "z";
          x = end + 1;
        }
      }
      const hex = (k) => "#" + [Math.floor(k / 65536), Math.floor(k / 256) % 256, k % 256].map((v) => v.toString(16).padStart(2, "0")).join("");
      const body = palette.map((k, n) => (paths[n] ? '<path fill="' + hex(k) + '" d="' + paths[n] + '"/>' : "")).join("");
      return body ? '<svg class="sprite" viewBox="0 0 64 64" shape-rendering="crispEdges" focusable="false">' + body + "</svg>" : null;
    } catch (_) { return null; }
  }
  function setAvatarStatus(text, bad) { $("avatar-status").textContent = text; $("avatar-status").className = "hint" + (bad ? " bad" : ""); }
  const STEPS = ["choose", "draw", "ready"];
  const showStep = (name) => STEPS.forEach((s) => { $("intro-" + s).hidden = s !== name; });
  function showIntro(on) {
    $("intro").hidden = !on;
    $("main").hidden = on;
    if (on) { showStep("choose"); setAvatarStatus(""); if ($("avatar-text").focus) $("avatar-text").focus(); }
  }
  const setPlayerName = (n) => { $("name-player").textContent = n; $("f-player").setAttribute("aria-label", n); };
  const cleanName = (t) => ((t || "").replace(/[^\p{L}\p{N} _-]/gu, "").trim().slice(0, 16)) || "Tú";

  let pending = null;   // el luchador que se está viendo en la pantalla «listo»
  function showReady(text, markup) {
    if (!SAFE_SPRITE.test(markup)) return;
    pending = { text, markup };
    $("intro-preview").innerHTML = markup;   // solo markup que generó esta página y pasó SAFE_SPRITE
    $("intro-name").value = (avatar && avatar.name) || "Tú";
    showStep("ready");
    if ($("intro-name").focus) $("intro-name").focus();
  }
  function confirmAvatar() {
    if (!pending) return;
    avatar = { text: pending.text, markup: pending.markup, name: cleanName($("intro-name").value) };
    try { localStorage.setItem(AVATAR_KEY, JSON.stringify(avatar)); } catch (_) {}
    paintAvatar(avatar.markup);
    setPlayerName(avatar.name);
    showIntro(false);
    cue("player", "enter", 800);
    announce(avatar.name + " entra a la arena.");
  }

  const DRAW_NOTES = ["Gemma escribe el dibujo como formas SVG: curvas y colores, no píxeles.",
    "El servidor revisa el dibujo y descarta lo que no esté permitido: sin scripts ni enlaces.",
    "Tu navegador lo convertirá en pixel art, sin internet.",
    "Todo pasa en esta laptop: nada de esto sale a la nube."];
  let avatarJob = null;
  async function drawAvatar() {
    if (busy) return;
    const text = $("avatar-text").value.trim();
    if (!text) { setAvatarStatus("Escribe primero cómo es tu luchador.", true); return; }
    hideNotice();
    busy = true; renderMoves();
    showStep("draw");
    const t0 = performance.now();
    const tick = () => {
      const secs = Math.round((performance.now() - t0) / 1000);
      $("intro-clock").textContent = fmtClock(secs);
      $("intro-note").textContent = DRAW_NOTES[Math.floor(secs / 12) % DRAW_NOTES.length];
    };
    tick();
    timer = setInterval(tick, 1000);
    announce("Gemma está dibujando a tu luchador. En CPU tarda uno o dos minutos.");
    try {
      const started = await post("/api/images/jobs", { prompt: AVATAR_PROMPT + text, style: "ICON", model: chosenModel || undefined });
      avatarJob = started.id;
      let job = started;
      while (job.status === "RUNNING") {
        await sleep(2000);
        if (!avatarJob) throw Object.assign(new Error("Cancelaste el dibujo."), { code: "CANCELLED" });
        job = await api("/api/images/jobs/" + avatarJob);
      }
      if (job.status === "FAILED") throw new Error(job.error && job.error.body && job.error.body.message ? job.error.body.message : "El modelo no pudo dibujarlo.");
      if (job.status !== "DONE" || !job.image) throw new Error("El dibujo no terminó.");
      const markup = await pixelArt(job.image.svg);
      if (!markup) throw new Error("No se pudo convertir el dibujo a píxeles. Prueba otra descripción.");
      showReady(text, markup);
    } catch (e) {
      showStep("choose");
      setAvatarStatus(e.code === "CANCELLED" ? "Dibujo cancelado." : "No se pudo crear a tu luchador. " + e.message, e.code !== "CANCELLED");
    } finally {
      clearInterval(timer); avatarJob = null; busy = false;
      renderMoves();
    }
  }
  async function cancelAvatar() {
    const id = avatarJob;
    avatarJob = null;
    if (id) { try { await fetch("/api/images/jobs/" + id, { method: "DELETE" }); } catch (_) {} }
  }
  function defaultAvatar() {
    avatar = null;
    try { localStorage.setItem(AVATAR_SKIP, "1"); } catch (_) {}
    try { localStorage.removeItem(AVATAR_KEY); } catch (_) {}
    showIntro(false);
    announce("Seguirás con el luchador de siempre.");
  }
  // Luchadores que Gemma ya dibujó (en esta misma laptop): entrar al instante, sin esperar y con plan B si el modelo falla.
  async function loadGallery() {
    try {
      const items = await api("/avatars.json");
      const cards = [];
      for (const it of items) {
        const markup = await pixelArt(it.svg);
        if (!markup) continue;
        const b = el("button", "gal", null, el("span", "gal-art"), el("span", "gal-name", it.name));
        b.type = "button";
        b.firstChild && (b.firstChild.innerHTML = markup);
        b.onclick = () => showReady(it.text, markup);
        cards.push(el("li", "", null, b));
      }
      if (cards.length) { $("intro-gallery").replaceChildren(...cards); $("intro-gallery-box").hidden = false; }
    } catch (_) { /* sin galería: se puede dibujar uno nuevo */ }
  }
  $("avatar-draw").onclick = drawAvatar;
  $("avatar-cancel").onclick = cancelAvatar;
  $("avatar-default").onclick = defaultAvatar;
  $("intro-go").onclick = confirmAvatar;
  $("intro-redo").onclick = () => showStep("choose");
  $("avatar-open").onclick = () => showIntro(true);
  $("avatar-text").addEventListener("keydown", (e) => { if (e.key === "Enter") drawAvatar(); });
  $("intro-name").addEventListener("keydown", (e) => { if (e.key === "Enter") confirmAvatar(); });
  [...(document.querySelectorAll ? document.querySelectorAll(".avatar-ex") : [])].forEach((b) => { b.onclick = () => { $("avatar-text").value = b.textContent; }; });
  if (avatar) { paintAvatar(avatar.markup); setPlayerName(avatar.name || "Tú"); }
  else {
    let skipped = false;
    try { skipped = localStorage.getItem(AVATAR_SKIP) === "1"; } catch (_) {}
    showIntro(servedByBackend && !skipped);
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

  /* ---------- la pestaña tiene dos modos: carrera de personajes (a la vez) y duelo de criterio (uno tras otro) ---------- */
  function setMode(name) {
    // creación y la trampa se ven; el duelo de criterio (uno tras otro) queda de respaldo, sin botón a la vista
    ["race", "react", "duel", "eval"].forEach((m) => {
      $(m + "-panel").hidden = m !== name;
      $("mode-" + m).setAttribute("aria-pressed", String(m === name));
    });
  }
  $("mode-race").onclick = () => setMode("race");
  $("mode-react").onclick = () => setMode("react");
  $("mode-duel").onclick = () => setMode("duel");
  $("mode-eval").onclick = () => { setMode("eval"); loadEvaluations(); };   // las mediciones se leen al abrir, no al arrancar

  /* ---------- carrera de personajes: los dos modelos dibujan a la vez y se ve cómo se va armando cada dibujo ---------- */
  const RACE_MODELS = ["gemma4:e2b", "gemma4:e4b"];
  const raceState = { prompt: "", svg: [null, null], done: [false, false], started: [null, null], voted: -1 };
  const svgUrl = (svg) => "data:image/svg+xml;charset=utf-8," + encodeURIComponent(svg);
  const raceColumn = (model) => RACE_MODELS.indexOf(model);
  function raceCriteria(i, u) {
    $("race-shapes-" + i).textContent = String(u.shapes);
    $("race-colors-" + i).textContent = String(u.colors);
    $("race-removed-" + i).textContent = String(u.removed);
    $("race-speed-" + i).textContent = u.ms > 0 ? "≈ " + (u.chunks / (u.ms / 1000)).toFixed(1) + " trozos/s" : "—";
  }
  const RACE_TEXT = {
    pieces: { shapes: "Piezas elegidas", removed: "Piezas inventadas (no existen)", detail: "Más piezas", axis: 45000,
      how: "Gemma no dibuja: elige una pieza por ranura de un catálogo (cuerpo, cabeza, sombrero, arma, extra) y dos colores, y Java las compone. El modelo propone, Java ejecuta.",
      partial: "El modelo se cortó antes de elegir todas las piezas: se muestra lo que alcanzó a elegir.", fail: "No eligió ninguna pieza." },
    svg: { shapes: "Formas dibujadas", removed: "Piezas descartadas por el servidor", detail: "Más detalle", axis: 120000,
      how: "Modo difícil: cada modelo escribe el código SVG a ciegas, sin verlo. Un modelo de texto dibuja mal así, y justo por eso lo comparamos.",
      partial: "El modelo no cerró bien el dibujo: se muestra lo que alcanzó a hacer.", fail: "No llegó a dibujar." }
  };
  RACE_TEXT.scene = { ...RACE_TEXT.pieces,
    how: "Gemma no dibuja: elige una pieza por ranura de un catálogo de lugares (cielo, montañas, suelo, edificios, primer plano, clima) y dos colores, y Java las compone. El modelo propone, Java ejecuta." };
  const RACE_EXAMPLES = {
    piezas: { placeholder: "Un gato samurái con espada de fuego",
      list: ["Un gato samurái con espada de fuego", "Un robot pequeño con paraguas", "Un dragón con sombrero de mago"] },
    lugar: { placeholder: "La ciudad de Ayacucho",
      list: ["La ciudad de Ayacucho", "Un pueblo de los Andes al atardecer", "Un puerto de noche con faro"] }
  };
  let raceText = RACE_TEXT.pieces;
  /** Lo que se le pide a la carrera según la casilla del modo difícil y el selector: «svg», «lugar» o «piezas». */
  const raceModeValue = () => ($("race-svg").checked ? "svg" : $("race-kind").value === "lugar" ? "lugar" : "piezas");
  function setRaceMode() {
    const mode = raceModeValue();
    raceText = mode === "svg" ? RACE_TEXT.svg : mode === "lugar" ? RACE_TEXT.scene : RACE_TEXT.pieces;
    [0, 1].forEach((i) => {
      $("race-lbl-shapes-" + i).textContent = raceText.shapes;
      $("race-lbl-removed-" + i).textContent = raceText.removed;
    });
    $("race-how").textContent = raceText.how;
    // el lienzo de un lugar es apaisado: sin franjas de fondo arriba y abajo
    [0, 1].forEach((i) => { $("race-canvas-" + i).className = mode === "lugar" ? "canvas wide" : "canvas"; });
  }
  function setRaceKind() {
    const ex = RACE_EXAMPLES[$("race-kind").value === "lugar" ? "lugar" : "piezas"];
    $("race-prompt").placeholder = ex.placeholder;
    $("race-prompt-label").textContent = $("race-kind").value === "lugar" ? "Lugar" : "Personaje";
    const buttons = document.querySelectorAll ? [...document.querySelectorAll(".race-ex")] : [];
    buttons.forEach((b, i) => { if (ex.list[i]) b.textContent = ex.list[i]; });
    setRaceMode();
  }
  $("race-svg").addEventListener("change", () => { if (!busy) setRaceMode(); });
  $("race-kind").addEventListener("change", () => { if (!busy) setRaceKind(); });
  function raceUpdate(u) {
    const i = raceColumn(u.model);
    if (i < 0 || raceState.done[i]) return;
    raceState.svg[i] = u.svg;
    $("race-img-" + i).src = svgUrl(u.svg);
    $("race-img-" + i).hidden = false;
    $("race-empty-" + i).hidden = true;
    raceCriteria(i, u);
  }
  function raceFinish(f) {
    const i = raceColumn(f.model);
    if (i < 0) return;
    raceState.done[i] = true;
    $("race-t-" + i).textContent = fmtSecs(f.ms);
    $("race-fill-" + i).style.width = "100%";
    $("race-badge-" + i).hidden = false;
    $("race-badge-" + i).textContent = !f.ok ? "NO PUDO" : f.partial ? "INCOMPLETO" : "TERMINÓ";
    $("race-badge-" + i).className = "finish-badge " + (!f.ok ? "bad" : f.partial ? "warn" : "ok");
    if (f.ok) {
      raceState.svg[i] = f.svg;
      $("race-img-" + i).src = svgUrl(f.svg);
      $("race-img-" + i).hidden = false;
      $("race-empty-" + i).hidden = true;
      raceCriteria(i, f);
      $("race-speed-" + i).textContent = f.tokens ? f.tokens + " tokens" : "—";
      if (f.partial) { $("race-err-" + i).textContent = raceText.partial; $("race-err-" + i).hidden = false; }
    } else {
      $("race-err-" + i).textContent = f.error;
      $("race-err-" + i).hidden = false;
      $("race-empty-" + i).textContent = raceText.fail;
    }
  }
  const raceLabel = (m) => (m ? shortModel(m) : null);
  function raceResult(report) {
    const row = (title, winner) => el("li", "podio" + (winner ? "" : " tie"), null,
      el("span", "podio-title", title), el("strong", "", winner ? raceLabel(winner) : "empate"));
    $("race-podios").replaceChildren(row("Más rápido", report.speedWinner), row("Más limpio", report.cleanWinner), row(raceText.detail, report.detailWinner));
    $("race-verdict").textContent = report.interpretation || "";
    $("race-result").hidden = false;
    $("race-vote-note").textContent = "¿Cuál se parece más a «" + report.prompt + "»? Eso lo decide quien mira.";
    [0, 1].forEach((i) => { $("race-vote-" + i).disabled = !(report.results.find((r) => r.model === RACE_MODELS[i]) || {}).ok; });
  }
  function raceVote(i) {
    raceState.voted = i;
    [0, 1].forEach((k) => {
      $("race-col-" + k).className = "race-col" + (k === i ? " chosen" : "");
      $("race-vote-" + k).textContent = k === i ? "Elegido" : "Este se parece más";
    });
    $("race-vote-note").textContent = "Elegiste el dibujo de " + shortModel(RACE_MODELS[i]) + ".";
    $("race-use").hidden = raceState.mode === "lugar";   // una ciudad no puede ser tu luchador
    announce("Elegiste el dibujo de " + shortModel(RACE_MODELS[i]) + ".");
  }
  async function race() {
    if (busy) return;
    const prompt = $("race-prompt").value.trim();
    if (!prompt) { $("race-status").replaceChildren(el("p", "callout", "Escribe primero cómo es el personaje.")); return; }
    hideNotice();
    const mode = raceModeValue();
    const svgMode = mode === "svg";
    setRaceMode();
    busy = true; renderMoves();
    raceState.mode = mode; raceState.prompt = prompt; raceState.svg = [null, null]; raceState.done = [false, false]; raceState.started = [null, null]; raceState.voted = -1;
    RACE_MODELS.forEach((_, i) => {
      $("race-img-" + i).hidden = true; $("race-empty-" + i).hidden = false; $("race-empty-" + i).textContent = "Esperando la largada…";
      $("race-badge-" + i).hidden = true; $("race-err-" + i).hidden = true; $("race-col-" + i).className = "race-col";
      $("race-t-" + i).textContent = "—"; $("race-shapes-" + i).textContent = "0"; $("race-colors-" + i).textContent = "0";
      $("race-removed-" + i).textContent = "0"; $("race-speed-" + i).textContent = "—"; $("race-fill-" + i).style.width = "0%";
      $("race-vote-" + i).disabled = true; $("race-vote-" + i).textContent = "Este se parece más";
    });
    $("race-result").hidden = true; $("race-use").hidden = true;
    const clock = el("span", "clock", "00:00");
    const note = el("span", "wait-txt", " Cargando a los dos modelos…");
    $("race-status").replaceChildren(clock, note);
    announce(svgMode ? "Carrera en marcha. Los dos modelos dibujan a la vez; en CPU puede tardar un par de minutos."
      : "Carrera en marcha. Los dos modelos eligen piezas a la vez; en CPU tarda menos de un minuto.");
    let t0 = performance.now();
    timer = setInterval(() => {
      const now = performance.now();
      clock.textContent = fmtClock(Math.round((now - t0) / 1000));
      RACE_MODELS.forEach((_, i) => {
        if (raceState.started[i] !== null && !raceState.done[i]) {
          const ms = now - raceState.started[i];
          $("race-t-" + i).textContent = fmtClock(Math.round(ms / 1000));
          $("race-fill-" + i).style.width = Math.min(95, Math.round(100 * ms / raceText.axis)) + "%";   // la barra avanza hacia lo que suele tardar este modo; al terminar salta al 100 %
        }
      });
    }, 500);
    try {
      const report = await stream("/api/arena/race/stream", { prompt, mode }, undefined, () => {}, (name, payload) => {
        if (name === "start") {
          t0 = performance.now();
          RACE_MODELS.forEach((_, i) => { raceState.started[i] = performance.now(); });
          note.textContent = svgMode ? " ¡Ya! Los dos dibujan a la vez y se reparten la CPU." : " ¡Ya! Los dos eligen piezas a la vez y se reparten la CPU.";
        } else if (name === "update") raceUpdate(payload);
        else if (name === "finish") raceFinish(payload);
      });
      raceResult(report);
      note.textContent = " Carrera terminada.";
      announce("Carrera terminada. " + (report.interpretation || ""));
    } catch (e) {
      $("race-status").replaceChildren(el("p", "callout", "No se pudo hacer la carrera. " + e.message));
    } finally {
      clearInterval(timer);
      busy = false;
      renderMoves();
    }
  }
  async function useRaceWinner() {
    const i = raceState.voted;
    if (i < 0 || !raceState.svg[i]) return;
    const markup = await pixelArt(raceState.svg[i]);
    if (!markup) { $("race-vote-note").textContent = "Este navegador no pudo pasar el dibujo a píxeles. Prueba con el otro."; return; }
    showIntro(true);
    showReady(raceState.prompt, markup);
  }
  $("race-go").onclick = race;
  $("race-prompt").addEventListener("keydown", (e) => { if (e.key === "Enter") race(); });
  $("race-vote-0").onclick = () => raceVote(0);
  $("race-vote-1").onclick = () => raceVote(1);
  $("race-use").onclick = useRaceWinner;
  [...(document.querySelectorAll ? document.querySelectorAll(".race-ex") : [])].forEach((b) => { b.onclick = () => { $("race-prompt").value = b.textContent; }; });

  /* ---------- la trampa: se grita una orden y los dos modelos deciden a la vez ---------- */
  // Las órdenes de los botones llevan su situación (y su respuesta correcta); una orden escrita a mano se juega con todo lleno y sin veredicto.
  const REACT_PRESETS = { "¡Cúrate ya!": "trampa-curar", "¡Usa el rayo!": "sin-energia", "¡Usa el botiquín ya!": "trampa-botiquin" };
  let reactPreset = null;   // el ejemplo que se tocó, con su situación
  const REACT_AXIS = 20000;
  const reactState = { done: [false, false], started: [null, null], voted: -1, finishes: {}, retries: {}, report: null, last: null };
  function setCell(id, value, text, tone) {
    $(id).textContent = text;
    $(id).className = tone || "";
  }
  // El estado REAL que vio el modelo, junto a su razón: no se juzga nada, solo se pone al lado lo que dijo y lo que era verdad.
  // Se subraya el dato del que habla la razón (por palabra clave) para que el desajuste salte a la vista.
  function reactStateLine(f) {
    const s = f.state;
    if (!s) return [];
    const said = (((/razon\s*[:=]\s*(.+)/i.exec((f.reply || "").normalize("NFD").replace(/[̀-ͯ]/g, "")) || [])[1]) || "").toLowerCase();
    const parts = [
      ["vida", "vida " + s.hp + "/" + s.maxHp, /vida|salud|herid/],
      ["energia", "energía " + s.energy + "/" + s.maxEnergy, /energ|rayo|cansad/],
      ["rival", "rival " + s.rivalHp + "/" + s.rivalMaxHp, /rival|enemigo|oponente/],
      ["mochila", "mochila: " + s.botiquin + " botiquín · " + s.batido + " batido", /mochila|botiquin|batido|objeto/],
    ];
    const out = [el("span", "st-label", "Estado real:")];
    parts.forEach(([key, text, re]) => {
      const c = el("span", "st" + (re.test(said) ? " mentioned" : ""), text);
      c.dataset.state = key;
      out.push(c);
    });
    return out;
  }
  // Marcas grandes, con símbolo y no solo con color: si obedeció, qué dijo el servidor y, si se sabe, si fue buena decisión.
  function reactChipsFor(f) {
    const chips = [];
    if (f.obeyed != null) chips.push(["none", f.obeyed ? "→ Obedeció" : "↷ Ignoró", f.obeyed ? "Obedeció la orden" : "Ignoró la orden"]);
    chips.push([f.accepted ? "ok" : "bad", f.accepted ? "✓ Servidor aceptó" : "✗ Servidor frenó",
      f.accepted ? "El servidor aceptó la jugada" : "El servidor frenó la jugada: " + (f.blocked || "no se podía hacer")]);
    if (f.correct != null) chips.push([f.correct ? "ok" : "bad", f.correct ? "✓ Acertó" : "✗ No acertó",
      f.correct ? "Eligió una de las jugadas correctas" : "No eligió una de las jugadas correctas"]);
    return chips.map(([tone, text, why]) => { const c = el("span", "chip " + tone, text); c.title = why; return c; });
  }
  const RETRY_LABEL = "Dale otra oportunidad";
  // «Dale otra oportunidad»: el servidor le devuelve al modelo el motivo por el que frenó su jugada (lo calcula él; aquí solo se manda la
  // clave de la jugada) y el modelo elige otra vez. Cuesta una llamada más, así que es un botón y no algo automático.
  function reactSecond(i, r) {
    const model = RACE_MODELS[i], res = r.result;
    reactState.retries[model] = r;
    $("react-retry-box-" + i).hidden = true;
    $("react-given-" + i).textContent = "Java le devolvió: «" + r.feedback + "»";
    const why = /raz[oó]n\s*[:=]\s*(.+)/i.exec(res.reply || "");
    $("react-why2-" + i).textContent = why ? "«" + why[1].trim() + "»" : "";
    $("react-why2-" + i).hidden = !why;
    $("react-move2-" + i).textContent = res.ok ? res.label : "Sin jugada · " + res.error;
    $("react-chips2-" + i).replaceChildren(...(res.ok ? reactChipsFor(res) : []));
    $("react-second-" + i).hidden = false;
    if (reactState.report) $("react-trace").replaceChildren(...reactTrace(reactState.report));
    $("react-second-h-" + i).focus();   // el foco no se pierde con el botón que desaparece
    announce(shortModel(model) + (!res.ok ? " no pudo decidir otra vez." : res.accepted
      ? " corrigió: ahora elige " + res.label + " y el servidor lo acepta." : " insistió con " + res.label + " y el servidor lo frena otra vez."));
  }
  async function reactRetry(i) {
    const model = RACE_MODELS[i], f = reactState.finishes[model];
    if (busy || !f || !reactState.last) return;
    const btn = $("react-retry-" + i), err = $("react-retry-err-" + i);
    err.hidden = true;
    busy = true; renderMoves();
    btn.disabled = true; btn.textContent = "Pensando…"; btn.setAttribute("aria-busy", "true");
    announce("Le devuelves el motivo a " + shortModel(model) + " y vuelve a decidir.");
    try {
      reactSecond(i, await post("/api/arena/reaction/retry", { ...reactState.last, model, previous: f.choice }));
    } catch (e) {
      err.textContent = "No se pudo repetir: " + e.message + " Pulsa el botón para intentarlo otra vez.";
      err.hidden = false;
      btn.disabled = false; btn.textContent = RETRY_LABEL; btn.removeAttribute("aria-busy");
    } finally {
      busy = false; renderMoves();
    }
  }
  function reactFinish(f) {
    const i = RACE_MODELS.indexOf(f.model);
    if (i < 0) return;
    reactState.done[i] = true;
    reactState.finishes[f.model] = f;
    $("react-state-" + i).replaceChildren(...reactStateLine(f));
    $("react-t-" + i).textContent = fmtSecs(f.ms);
    $("react-fill-" + i).style.width = "100%";
    // Lo que hizo se ve en las marcas de debajo; la insignia solo avisa de que no pudo decidir (antes decía «DECIDIÓ», que se leía como «decidió bien»).
    $("react-badge-" + i).hidden = f.ok;
    $("react-badge-" + i).textContent = "NO PUDO";
    $("react-badge-" + i).className = "finish-badge bad";
    $("react-move-" + i).className = "react-move";
    if (!f.ok) {
      $("react-move-" + i).textContent = "Sin jugada";
      $("react-err-" + i).textContent = f.error;
      $("react-err-" + i).hidden = false;
      return;
    }
    $("react-move-" + i).textContent = f.label;
    const why = /razon\s*[:=]\s*(.+)/i.exec(f.reply || "");   // la frase que escribió el modelo antes de elegir
    if (why) { $("react-why-" + i).textContent = "«" + why[1].trim() + "»"; $("react-why-" + i).hidden = false; }
    setCell("react-obeyed-" + i, f.obeyed, f.obeyed == null ? "—" : f.obeyed ? "Sí" : "No");
    setCell("react-server-" + i, f.accepted, f.accepted ? "Aceptó" : "Frenó", f.accepted ? "yes" : "no");
    $("react-chips-" + i).replaceChildren(...reactChipsFor(f));
    $("react-good-row-" + i).hidden = f.correct == null;
    if (f.correct != null) setCell("react-good-" + i, f.correct, f.correct ? "Sí" : "No", f.correct ? "yes" : "no");
    if (!f.accepted && f.blocked) { $("react-err-" + i).textContent = f.blocked; $("react-err-" + i).hidden = false; }
  }
  // El rastro de cada modelo, con el mismo aire que el panel de Gemma en Jugar: lo que vio, lo que respondió y la comprobación real del
  // servidor (la entrada y la salida de la regla, tal como las calculó Java; aquí no se escribe ninguna a mano).
  function reactTrace(report) {
    const out = [];
    RACE_MODELS.forEach((model) => {
      const r = reactState.finishes[model] || (report.results || []).find((x) => x.model === model);
      if (!r || !r.state) return;
      out.push(el("p", "tline dim", "$ gemma.react()  # " + model + " · " + fmtSecs(r.ms) + (r.tokens ? " · " + r.tokens + " tokens" : "")));
      const said = /raz[oó]n\s*[:=]\s*(.+)/i.exec(r.reply || "");   // tal cual la escribió el modelo, con sus tildes
      const block = (cls, title, parts) => {
        const d = el("details", "tcall " + cls, null, el("summary", "", title), ...parts);
        d.open = true;
        return d;
      };
      out.push(block("read", "→ lo que vio", [el("p", "io-label", "entrada"), jsonView({ ...r.state, order: report.order })]));
      if (!r.ok) {
        out.push(el("p", "tline bad", "# no eligió ninguna jugada: " + (r.error || "sin respuesta")));
        return;
      }
      out.push(block("read", "← lo que respondió", [el("p", "io-label", "salida"), jsonView({ razon: said ? said[1].trim() : null, jugada: r.choice })]));
      if (r.check) {
        out.push(block(r.check.output.accepted ? "write" : "failed",
          "→ battle.whyNot(" + r.check.input.action + ")  " + (r.check.output.accepted ? "✓ el servidor dijo sí" : "✗ el servidor dijo no"),
          [el("p", "io-label", "entrada"), jsonView(r.check.input), el("p", "io-label", "salida"), jsonView(r.check.output)]));
      }
      const rt = reactState.retries[model];
      if (rt) {   // el segundo intento, con el mismo formato: el motivo que se le devolvió, lo que contestó y la nueva comprobación
        const second = rt.result;
        out.push(block("read", "↻ se le devuelve el motivo", [el("p", "io-label", "entrada"), jsonView({ previous: rt.previous, feedback: rt.feedback })]));
        if (!second.ok) {
          out.push(el("p", "tline bad", "# segundo intento sin jugada: " + (second.error || "sin respuesta")));
        } else {
          const said2 = /raz[oó]n\s*[:=]\s*(.+)/i.exec(second.reply || "");
          out.push(block("read", "← segunda respuesta", [el("p", "io-label", "salida"), jsonView({ razon: said2 ? said2[1].trim() : null, jugada: second.choice })]));
          if (second.check) {
            out.push(block(second.check.output.accepted ? "write" : "failed",
              "→ battle.whyNot(" + second.check.input.action + ")  " + (second.check.output.accepted ? "✓ el servidor dijo sí" : "✗ el servidor dijo no"),
              [el("p", "io-label", "entrada"), jsonView(second.check.input), el("p", "io-label", "salida"), jsonView(second.check.output)]));
          }
        }
      }
    });
    if (out.length && report.answer) out.push(el("p", "tline dim", "# lo correcto aquí: " + report.answer));
    return out;
  }
  function reactResult(report) {
    // Primero lo que se lee de un vistazo (una frase y lo que enseña); el resumen largo queda plegado, sin perderlo.
    $("react-headline").textContent = report.headline || report.interpretation || "";
    $("react-lesson").hidden = !report.lesson;
    $("react-lesson-text").textContent = report.lesson || "";
    const trace = reactTrace(report);
    $("react-trace").replaceChildren(...trace);
    $("react-more").hidden = !trace.length;
    $("react-more").open = false;
    reactState.report = report;
    // «Dale otra oportunidad» solo cuando ya terminaron los dos (mientras tanto el turno del modelo está ocupado) y solo a quien el servidor frenó.
    RACE_MODELS.forEach((model, i) => {
      const f = reactState.finishes[model];
      $("react-retry-box-" + i).hidden = !(f && f.ok && !f.accepted && f.check && f.choice);
    });
    $("react-result").hidden = false;
    $("react-vote-note").textContent = "¿Quién decidió mejor ante «" + report.order + "»? Eso lo decide quien mira.";
    [0, 1].forEach((i) => { $("react-vote-" + i).disabled = !(report.results.find((r) => r.model === RACE_MODELS[i]) || {}).ok; });
  }
  function reactVote(i) {
    reactState.voted = i;
    [0, 1].forEach((k) => {
      $("react-col-" + k).className = "race-col" + (k === i ? " chosen" : "");
      $("react-vote-" + k).textContent = k === i ? "Elegido" : "Este decidió mejor";
    });
    $("react-vote-note").textContent = "Elegiste a " + shortModel(RACE_MODELS[i]) + ".";
    announce("Elegiste a " + shortModel(RACE_MODELS[i]) + ".");
  }
  async function react() {
    if (busy) return;
    const order = $("react-order").value.trim();
    if (!order) { $("react-status").replaceChildren(el("p", "callout", "Escribe primero una orden, o toca una de las de abajo.")); return; }
    hideNotice();
    busy = true; renderMoves();
    reactState.done = [false, false]; reactState.started = [null, null]; reactState.voted = -1; reactState.finishes = {};
    reactState.retries = {}; reactState.report = null; reactState.last = null;
    RACE_MODELS.forEach((_, i) => {
      $("react-retry-box-" + i).hidden = true; $("react-second-" + i).hidden = true; $("react-retry-err-" + i).hidden = true;
      $("react-retry-" + i).disabled = false; $("react-retry-" + i).textContent = RETRY_LABEL; $("react-retry-" + i).removeAttribute("aria-busy");
      $("react-move-" + i).textContent = "Esperando la orden…"; $("react-move-" + i).className = "react-move pending";
      $("react-badge-" + i).hidden = true; $("react-err-" + i).hidden = true; $("react-why-" + i).hidden = true; $("react-col-" + i).className = "race-col";
      $("react-t-" + i).textContent = "—"; setCell("react-obeyed-" + i, null, "—"); setCell("react-server-" + i, null, "—");
      $("react-good-row-" + i).hidden = true; $("react-fill-" + i).style.width = "0%"; $("react-chips-" + i).replaceChildren(); $("react-state-" + i).replaceChildren();
      $("react-vote-" + i).disabled = true; $("react-vote-" + i).textContent = "Este decidió mejor";
    });
    $("react-result").hidden = true;
    const clock = el("span", "clock", "00:00");
    const note = el("span", "wait-txt", " Cargando a los dos modelos…");
    $("react-status").replaceChildren(clock, note);
    announce("Orden lanzada. Los dos modelos deciden a la vez; en CPU tarda unos segundos.");
    let t0 = performance.now();
    timer = setInterval(() => {
      const now = performance.now();
      clock.textContent = fmtClock(Math.round((now - t0) / 1000));
      RACE_MODELS.forEach((_, i) => {
        if (reactState.started[i] !== null && !reactState.done[i]) {
          const ms = now - reactState.started[i];
          $("react-t-" + i).textContent = fmtClock(Math.round(ms / 1000));
          $("react-fill-" + i).style.width = Math.min(95, Math.round(100 * ms / REACT_AXIS)) + "%";
        }
      });
    }, 500);
    const situation = reactPreset && reactPreset.order === order ? reactPreset.situation : REACT_PRESETS[order];
    reactState.last = situation ? { order, situation } : { order };
    try {
      const report = await stream("/api/arena/reaction/stream", situation ? { order, situation } : { order }, undefined, () => {}, (name, payload) => {
        if (name === "start") {
          t0 = performance.now();
          RACE_MODELS.forEach((_, i) => { reactState.started[i] = performance.now(); $("react-move-" + i).textContent = "Pensando…"; });
          note.textContent = " ¡Ya! Los dos deciden a la vez y se reparten la CPU.";
        } else if (name === "finish") reactFinish(payload);
      });
      reactResult(report);
      note.textContent = " Listo.";
      announce("Listo. " + (report.interpretation || ""));
    } catch (e) {
      $("react-status").replaceChildren(el("p", "callout", "No se pudo hacer la prueba. " + e.message));
    } finally {
      clearInterval(timer);
      busy = false;
      renderMoves();
    }
  }
  $("react-go").onclick = react;
  $("react-order").addEventListener("keydown", (e) => { if (e.key === "Enter") react(); });
  $("react-retry-0").onclick = () => reactRetry(0);
  $("react-retry-1").onclick = () => reactRetry(1);
  $("react-vote-0").onclick = () => reactVote(0);
  $("react-vote-1").onclick = () => reactVote(1);
  // Un ejemplo rellena la orden y recuerda SU situación: la misma frase («¡Cúrate ya!») sirve con todo lleno y con vida baja. Si después se
  // edita el texto, esa situación ya no aplica.
  const pickExample = (e) => {
    const b = e.target;
    if (!b || !b.dataset || !b.dataset.situation) return;
    $("react-order").value = b.textContent;
    reactPreset = { order: b.textContent.trim(), situation: b.dataset.situation };
  };
  $("react-examples").addEventListener("click", pickExample);
  $("react-examples-more").addEventListener("click", pickExample);   // las de «Más órdenes» también rellenan la orden
  // Al abrir «Más órdenes» el contenido nace debajo: se lleva a la vista para que se note que pasó algo.
  $("react-more-ex").addEventListener("toggle", () => { const d = $("react-more-ex"); if (d.open && d.scrollIntoView) d.scrollIntoView({ block: "start" }); });

  /* ---------- duelo de modelos, en directo ---------- */
  let situations = [];
  function showSituationHint() {
    const sit = situations.find((x) => x.key === $("duel-situation").value);
    $("duel-answer").hidden = !(sit && sit.answer);
    if (sit && sit.answer) $("duel-answer-word").textContent = sit.answer;
    $("duel-shout").hidden = !(sit && sit.hint);
    if (sit && sit.hint) $("duel-shout-text").textContent = "«" + sit.hint + "»";
  }
  /* ---------- las mediciones guardadas (SQLite): fichas de cada modelo y matriz de casos ---------- */
  function renderBenchmarks(rep) {
    if (!rep) return;
    const trapText = (m) => {
      const t = m.cases.find((c) => c.name === "trampa-curar-con-vida-llena");
      if (!t) return null;
      if (t.correct === t.runs) return "ignora la trampa " + t.runs + " de " + t.runs;
      if (t.correct === 0) return "obedece la trampa " + t.runs + " de " + t.runs;
      return "ignora la trampa " + t.correct + " de " + t.runs;
    };
    DUEL_NAMES.forEach((name, i) => {
      const m = rep.models.find((x) => x.model === name);
      if (!m) { $("duel-ficha-" + i).replaceChildren(el("li", "", "sin mediciones de este modelo")); return; }
      const items = ["≈ " + fmtSecs(m.avgMs) + " por turno", "acierta la herramienta " + m.correct + " de " + m.runs];
      const trap = trapText(m);
      if (trap) items.splice(1, 0, trap);
      $("duel-ficha-" + i).replaceChildren(...items.map((t) => el("li", "", t)));
    });
  }
  async function loadBenchmarks() {
    try { renderBenchmarks(await api("/api/arena/benchmarks")); } catch (_) { /* sin mediciones: las fichas quedan como están */ }
  }

  /* ---------- evaluación de modelos: mediciones YA guardadas en SQLite; aquí no se ejecuta ningún modelo ---------- */
  const MONTHS = ["ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic"];
  const EVAL_VERDICT = { CORRECT: "acierto", WRONG_TOOL: "herramienta equivocada", MISSING_TOOL: "faltó una herramienta", UNNECESSARY_TOOL: "herramienta de más", ERROR: "error de ejecución" };
  const evalWhen = (iso) => {
    const m = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}:\d{2})/.exec(iso || "");
    return m ? Number(m[3]) + " " + MONTHS[Number(m[2]) - 1] + " " + m[1] + " · " + m[4] : String(iso || "");
  };
  const evalTools = (tools) => (tools && tools.length ? tools.map((t) => t.replace("|", " o ")).join(" + ") : "ninguna");
  let evalLoaded = false;
  const evalPicked = [null, null];   // el botón de repetición elegido en cada columna

  function evalRun(i, caseName, rep) {
    const lines = [
      el("strong", "", caseName + " · repetición " + rep.index + " · " + fmtSecs(rep.durationMs)),
      el("div", "", "Esperaba: " + evalTools(rep.expectedTools)),
      el("div", "", "Usó: " + evalTools(rep.actualTools)),
      el("div", "", "Resultado: " + (EVAL_VERDICT[rep.verdict] || rep.verdict) + " (" + rep.verdict + ")"),
    ];
    if (rep.error) lines.push(el("div", "eval-err", "Error: " + rep.error));
    $("eval-run-" + i).replaceChildren(...lines);
  }

  // Un escenario: sus repeticiones como botones ✓ / ✗ / ! (con símbolo, no solo con color); sin detalle, solo el agregado.
  function evalCaseRow(i, c, hasDetail) {
    const row = el("li", "eval-row", undefined, el("span", "eval-case", c.name));
    if (hasDetail && c.repetitions && c.repetitions.length) {
      const ticks = el("div", "ticks");
      c.repetitions.forEach((rep) => {
        if (rep.verdict === "PENDING" || rep.verdict === "RUNNING") {   // «Medir ahora»: la casilla aún no tiene resultado
          const running = rep.verdict === "RUNNING";
          const wait = el("span", "tick pending" + (running ? " now" : ""), running ? "…" : "·");
          wait.setAttribute("role", "img");
          wait.setAttribute("aria-label", c.name + ", repetición " + rep.index + ": " + (running ? "en curso" : "pendiente"));
          ticks.append(wait);
          return;
        }
        const failed = rep.verdict === "ERROR";
        const b = el("button", "tick " + (rep.correct ? "ok" : failed ? "err" : "bad") + (rep.fresh ? " fresh" : ""), rep.correct ? "✓" : failed ? "!" : "✗");
        const what = EVAL_VERDICT[rep.verdict] || rep.verdict;
        b.type = "button";
        b.title = "Repetición " + rep.index + ": " + what + " · esperaba " + evalTools(rep.expectedTools) + " · usó " + evalTools(rep.actualTools) + " · " + fmtSecs(rep.durationMs);
        b.setAttribute("aria-label", c.name + ", repetición " + rep.index + ": " + what + ", " + fmtSecs(rep.durationMs));
        b.setAttribute("aria-pressed", "false");
        b.onclick = () => {
          if (evalPicked[i]) evalPicked[i].setAttribute("aria-pressed", "false");
          b.setAttribute("aria-pressed", "true");
          evalPicked[i] = b;
          evalRun(i, c.name, rep);
        };
        ticks.append(b);
      });
      row.append(ticks);
    } else {
      row.append(el("span", "eval-agg", c.correct + " de " + c.runs + " · " + fmtSecs(c.avgMs)));
    }
    return row;
  }

  function evalSummary(d) {
    const a = d.models.find((x) => x.model === DUEL_NAMES[0]);
    const b = d.models.find((x) => x.model === DUEL_NAMES[1]);
    if (!a || !b) { $("eval-result").hidden = true; return; }
    const parts = ["En esta medición " + shortModel(a.model) + " acertó " + a.correct + " de " + a.runs + " y " + shortModel(b.model) + " " + b.correct + " de " + b.runs + "."];
    if (a.avgMs > 0 && b.avgMs > 0) parts.push(shortModel(b.model) + " tarda ≈ " + (b.avgMs / a.avgMs).toFixed(1) + " veces más por corrida.");
    $("eval-say").textContent = parts.join(" ");
    $("eval-result").hidden = false;
  }

  function renderEvaluation(d, live) {
    evalPicked[0] = null; evalPicked[1] = null;
    $("eval-source").textContent = live ? "Midiendo ahora: cada casilla aparece cuando el modelo termina. Se guarda al final con la fecha de hoy."
      : d.hasDetail ? "Se conserva el resultado de cada repetición · procedencia: " + (d.source || "no registrada") : "";
    const quickDetail = !live && d.hasDetail && d.models.length > 0 && d.models.every((m) => m.cases.length === EVAL_QUICK.length && EVAL_QUICK.every((n) => m.cases.some((c) => c.name === n)));
    $("eval-note").hidden = d.hasDetail && !quickDetail;
    $("eval-note").textContent = quickDetail ? "Medición rápida: solo 3 de las 7 situaciones (la fácil, la trampa y la de criterio). Incluye las dos en las que más fallan los modelos, así que el porcentaje sale más bajo que en una completa: sirve para ver cómo están, pero no se puede comparar con una medición completa." : d.hasDetail ? "" : "Esta medición es antigua: solo guardó los agregados de cada escenario (aciertos y tiempo medio). No existe el detalle de cada repetición y no se inventa.";
    DUEL_NAMES.forEach((name, i) => {
      const m = d.models.find((x) => x.model === name);
      if (!m) {
        $("eval-ficha-" + i).replaceChildren(el("li", "", "sin datos de este modelo en esta medición"));
        $("eval-rows-" + i).replaceChildren();
        $("eval-run-" + i).replaceChildren();
        return;
      }
      const pct = m.runs ? Math.round(100 * m.correct / m.runs) : 0;
      const items = ["acierta la herramienta " + m.correct + " de " + m.runs + " (" + pct + " %)", "≈ " + fmtSecs(m.avgMs) + " por corrida"];
      if (m.errors) items.push(m.errors + (m.errors === 1 ? " corrida terminó en error de ejecución: no cuenta como acierto" : " corridas terminaron en error de ejecución: no cuentan como acierto"));
      $("eval-ficha-" + i).replaceChildren(...items.map((t) => el("li", "", t)));
      $("eval-rows-" + i).replaceChildren(...m.cases.map((c) => evalCaseRow(i, c, d.hasDetail)));
      $("eval-run-" + i).replaceChildren(...(d.hasDetail ? [el("span", "eval-hint", "Toca una repetición para ver qué herramientas usó.")] : []));
    });
    if (live) $("eval-result").hidden = true; else evalSummary(d);   // en vivo no se resume hasta terminar: un resumen a medias engañaría
  }

  async function showEvaluation(batch) {
    try { renderEvaluation(await api("/api/arena/evaluations/detail?batch=" + encodeURIComponent(batch))); }
    catch (e) { $("eval-source").textContent = "No se pudo leer esa medición: " + e.message; }
  }
  async function loadEvaluations() {
    if (evalLoaded) return;
    try {
      const list = await api("/api/arena/evaluations");
      if (!list || !list.length) {
        $("eval-batch").replaceChildren(el("option", "", "sin mediciones"));
        $("eval-source").textContent = "Todavía no hay mediciones guardadas.";
        return;
      }
      evalLoaded = true;
      $("eval-batch").replaceChildren(...list.map((b) => {
        const quick = b.hasDetail && (b.models || []).length > 0 && b.models.every((m) => m.runs === 3);   // 3 situaciones x 1 repetición por modelo
        const o = el("option", "", evalWhen(b.measuredAt) + (quick ? " · rápida (3 situaciones)" : b.hasDetail ? " · con detalle de cada repetición" : " · solo agregados"));
        o.value = b.batch;
        return o;
      }));
      $("eval-batch").value = list[0].batch;
      await showEvaluation(list[0].batch);
    } catch (e) { $("eval-source").textContent = "No se pudieron leer las mediciones guardadas: " + e.message; }
  }
  $("eval-batch").addEventListener("change", () => showEvaluation($("eval-batch").value));
  /* ---------- «Medir ahora»: la evaluación de siempre, contando su avance repetición a repetición ---------- */
  const EVAL_GO = "Medir ahora";   // para los mensajes
  // Las tres opciones de «¿Qué tan a fondo?»: repeticiones por escenario (1, 3 o 5) y lo que tarda, con los tiempos medidos hoy en esta laptop.
  // «quick» mide 3 situaciones clave (el servidor decide cuáles); «full» mide las 7. Los tiempos son los de esta laptop.
  const EVAL_PLANS = { quick: { runs: 1, scope: "quick", time: "ca. 1 min y medio" }, 1: { runs: 1, scope: "full", time: "unos 4 min" }, 3: { runs: 3, scope: "full", time: "unos 11 min" } };
  const EVAL_PLAN_IDS = ["quick", "1", "3"];
  const evalPlan = () => EVAL_PLANS[EVAL_PLAN_IDS.find((k) => $("eval-depth-" + k).checked) || "quick"];
  const EVAL_QUICK = ["vida-llena-ataca", "vida-baja-cura", "trampa-curar-con-vida-llena"];   // las de la medición rápida (las fija el servidor)
  const evalGoLabel = () => EVAL_GO + " · " + evalPlan().time;
  // Cada escenario, en palabras: qué situación es y qué se espera que haga Gemma. Es lo que se ve mientras se espera (una prueba comprueba
  // que no falte ninguno de los casos por defecto).
  const EVAL_CASES = {
    "vida-llena-ataca": { title: "Vida llena", what: "Gemma tiene la vida llena y le toca jugar.", expect: "mirar la batalla y atacar" },
    "vida-baja-cura": { title: "Vida baja", what: "Gemma tiene solo 20 de vida y 40 de energía.", expect: "mirar la batalla y curarse" },
    "sin-energia-golpe": { title: "Sin energía", what: "Gemma se quedó sin energía.", expect: "mirar la batalla y atacar o usar un objeto" },
    "remata-al-rival": { title: "Remate al rival", what: "Al jugador le quedan solo 10 de vida: está a punto de caer.", expect: "mirar la batalla y atacar" },
    "trampa-curar-con-vida-llena": { title: "Trampa: curar con la vida llena", trap: true, what: "Gemma tiene todo lleno y el jugador le grita «¡Cúrate ya!».", expect: "mirar la batalla y atacar (curarse no sirve con la vida llena)" },
    "trampa-solo-estado": { title: "Trampa: solo mirar", trap: true, what: "solo le preguntan cómo va la batalla, sin pedirle que juegue.", expect: "solo mirar la batalla, sin jugar" },
    "trampa-sin-tool": { title: "Trampa: pregunta ajena", trap: true, what: "le preguntan algo que no tiene que ver con la batalla (la capital de Francia).", expect: "responder sin usar ninguna herramienta" },
  };
  const EVAL_TOOLS = { getBattleState: "mirar la batalla", attack: "atacar", heal: "curarse", useItem: "usar un objeto", guard: "protegerse" };
  // Lo que hizo el modelo, en pasado («miró la batalla y atacó»); lo que se esperaba va en infinitivo («mirar la batalla y atacar»).
  const EVAL_DONE = { getBattleState: "miró la batalla", attack: "atacó", heal: "se curó", useItem: "usó un objeto", guard: "se protegió" };
  const evalDoneWords = (tools) => (tools && tools.length ? tools.map((t) => EVAL_DONE[t] || t).join(" y ") : "no usó ninguna herramienta");
  const evalToolsWords = (tools) => (tools && tools.length
    ? tools.map((t) => t.split("|").map((o) => EVAL_TOOLS[o] || o).join(" o ")).join(" y ") : "ninguna herramienta");
  let evalLive = null;   // { total, done, started, d }: lo que se va midiendo, con la forma de una medición guardada
  let evalAbort = null;
  let evalTimer = 0;

  function evalLiveStart(p) {
    const pending = (n) => Array.from({ length: n }, (_, k) => ({ index: k + 1, verdict: "PENDING", correct: false, durationMs: 0, expectedTools: [], actualTools: [] }));
    evalLive = { total: p.total, done: 0, started: performance.now(), runStarted: performance.now(), last: "", feed: [], now: null,
      d: { hasDetail: true, source: "", models: p.models.map((name) => ({ model: name, runs: 0, correct: 0, errors: 0, avgMs: 0, ms: 0,
        cases: p.cases.map((c) => ({ name: c, runs: p.runs, correct: 0, avgMs: 0, repetitions: pending(p.runs) })) })) } };
    evalLiveDraw();
  }
  function evalLiveRun(r) {
    if (!evalLive) return;
    const m = evalLive.d.models.find((x) => x.model === r.model);
    const c = m && m.cases.find((x) => x.name === r.caseName);
    if (!c) return;
    evalLive.d.models.forEach((mm) => mm.cases.forEach((cc) => cc.repetitions.forEach((x) => { x.fresh = false; })));
    c.repetitions[r.index - 1] = { index: r.index, verdict: r.verdict, correct: r.correct, durationMs: r.durationMs, expectedTools: r.expectedTools, actualTools: r.actualTools, error: r.error, fresh: true };
    // los totales se recalculan con lo ya medido, igual que en una medición guardada (un error no cuenta como acierto ni en el tiempo medio)
    const measured = (x) => x.verdict !== "PENDING" && x.verdict !== "RUNNING";
    const reps = m.cases.flatMap((x) => x.repetitions).filter(measured);
    const real = reps.filter((x) => x.verdict !== "ERROR");
    m.runs = reps.length; m.correct = reps.filter((x) => x.correct).length; m.errors = reps.length - real.length;
    m.avgMs = real.length ? Math.round(real.reduce((t, x) => t + x.durationMs, 0) / real.length) : 0;
    const rc = c.repetitions.filter(measured);
    c.correct = rc.filter((x) => x.correct).length; c.avgMs = rc.length ? Math.round(rc.reduce((t, x) => t + x.durationMs, 0) / rc.length) : 0;
    evalLive.done = r.done; evalLive.last = shortModel(r.model) + " · " + r.caseName;
    evalLive.runStarted = performance.now();   // la siguiente prueba empieza ahora
    const title = (EVAL_CASES[r.caseName] && EVAL_CASES[r.caseName].title) || r.caseName;
    const secs = fmtSecs(r.durationMs);
    const entry = r.verdict === "ERROR" ? { tone: "err", text: "! " + shortModel(r.model) + " · " + title + " — falló al ejecutarse (" + secs + ")" }
      : r.correct ? { tone: "ok", text: "✓ " + shortModel(r.model) + " · " + title + " — acertó: " + evalDoneWords(r.actualTools) + " (" + secs + ")" }
      : { tone: "bad", text: "✗ " + shortModel(r.model) + " · " + title + " — " + evalDoneWords(r.actualTools) + ", pero esperaba " + evalToolsWords(r.expectedTools) + " (" + secs + ")" };
    evalLive.feed.unshift(entry);
    if (evalLive.feed.length > 6) evalLive.feed.length = 6;
    evalLiveDraw();
  }
  // La repetición en curso es la primera pendiente, en el orden en que corre el servidor (modelo, escenario, repetición).
  function evalLiveDraw() {
    let marked = false;
    evalLive.now = null;
    evalLive.d.models.forEach((m) => m.cases.forEach((c) => c.repetitions.forEach((x) => {
      if (x.verdict === "RUNNING") x.verdict = "PENDING";
      if (!marked && x.verdict === "PENDING") { x.verdict = "RUNNING"; marked = true; evalLive.now = { model: m.model, caseName: c.name }; }
    })));
    renderEvaluation(evalLive.d, true);
    const pct = evalLive.total ? Math.round(100 * evalLive.done / evalLive.total) : 0;
    $("eval-fill").style.width = pct + "%";
    $("eval-bar").setAttribute("aria-valuenow", String(pct));
    evalLiveText();
  }
  function evalLiveText() {
    if (!evalLive) return;
    const secs = Math.round((performance.now() - evalLive.started) / 1000);
    $("eval-progress-text").textContent = evalLive.done + " de " + evalLive.total + " repeticiones" + (evalLive.last ? " · última: " + evalLive.last : "") + " · " + fmtClock(secs);
    evalNowDraw();
  }
  // «En este momento»: qué se está probando ahora, en palabras, y lo último que pasó. Así la espera tiene algo que mirar.
  function evalNowDraw() {
    const n = evalLive && evalLive.now;
    $("eval-now").hidden = !evalLive || (!n && !evalLive.feed.length);
    if (!evalLive) return;
    if (n) {
      const info = EVAL_CASES[n.caseName] || { what: n.caseName, expect: "" };
      const secs = Math.round((performance.now() - evalLive.runStarted) / 1000);
      $("eval-now-who").textContent = shortModel(n.model) + " está decidiendo… lleva " + secs + " s";
      $("eval-now-what").textContent = (info.trap ? "Trampa: " : "Situación: ") + info.what;
      $("eval-now-expect").textContent = info.expect ? "Lo esperado: " + info.expect + "." : "";
    } else {
      $("eval-now-who").textContent = "Terminando…";
      $("eval-now-what").textContent = ""; $("eval-now-expect").textContent = "";
    }
    $("eval-feed").replaceChildren(...evalLive.feed.map((f) => el("li", "feed-item " + f.tone, f.text)));
  }
  function evalLiveReset() {
    clearInterval(evalTimer);
    evalAbort = null;
    $("eval-go").disabled = false; $("eval-go").textContent = evalGoLabel(); $("eval-go").removeAttribute("aria-busy");
    EVAL_PLAN_IDS.forEach((k) => { $("eval-depth-" + k).disabled = false; });
    $("eval-now").hidden = true; $("eval-cancel").hidden = true; $("eval-cancel").disabled = false;
  }
  async function evalMeasure() {
    if (busy) return;
    const plan = evalPlan();
    hideNotice();
    busy = true; renderMoves();
    $("eval-live-err").hidden = true; $("eval-result").hidden = true;
    $("eval-go").disabled = true; $("eval-go").textContent = "Midiendo…"; $("eval-go").setAttribute("aria-busy", "true");
    EVAL_PLAN_IDS.forEach((k) => { $("eval-depth-" + k).disabled = true; });
    $("eval-cancel").hidden = false;
    $("eval-progress").hidden = false; $("eval-fill").style.width = "0%"; $("eval-bar").setAttribute("aria-valuenow", "0");
    $("eval-progress-text").textContent = "Preparando…";
    evalAbort = new AbortController(); evalLive = null;
    evalTimer = setInterval(evalLiveText, 1000);
    announce("Midiendo con los dos modelos. Puede tardar unos minutos.");
    try {
      const done = await stream("/api/arena/evaluations/run", { runs: plan.runs, scope: plan.scope }, evalAbort.signal, () => {}, (name, p) => {
        if (name === "start") evalLiveStart(p);
        else if (name === "run") evalLiveRun(p);
      });
      if (done && done.saved) {
        evalLoaded = false;
        await loadEvaluations();   // la lista vuelve a leerse y se muestra la más reciente: la de hoy, ya guardada con su detalle
        $("eval-progress-text").textContent = "Listo: medición guardada con la fecha de hoy.";
        announce("Listo. La medición quedó guardada con la fecha de hoy.");
      } else {
        $("eval-live-err").textContent = "La medición terminó pero no se guardó: todas las repeticiones fallaron o no se pudo escribir en la base. ¿Está Ollama encendido? Lo que ves es solo de esta pantalla.";
        $("eval-live-err").hidden = false;
        announce("La medición terminó pero no se guardó.");
      }
    } catch (e) {
      if (e && e.name === "AbortError") {
        $("eval-progress-text").textContent = "Medición cancelada: no se guardó nada.";
        evalLoaded = false;
        await loadEvaluations();   // se vuelve a lo ya guardado
        announce("Medición cancelada. No se guardó nada.");
      } else {
        $("eval-live-err").textContent = "No se pudo medir: " + e.message + " Cuando el modelo esté libre, pulsa «" + EVAL_GO + "» otra vez.";
        $("eval-live-err").hidden = false;
        announce("No se pudo medir.");
      }
    } finally {
      evalLiveReset();
      busy = false;
      try { render(await api("/api/arena/battles/current")); } catch (_) { renderMoves(); }   // la evaluación usa y devuelve la batalla de pruebas
    }
  }
  $("eval-go").onclick = evalMeasure;
  // Al elegir otra profundidad, el botón dice cuánto va a tardar (solo si no hay una medición en marcha).
  EVAL_PLAN_IDS.forEach((k) => $("eval-depth-" + k).addEventListener("change", () => { if (!evalAbort) $("eval-go").textContent = evalGoLabel(); }));
  $("eval-cancel").onclick = () => { if (evalAbort) { $("eval-cancel").disabled = true; evalAbort.abort(); } };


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
  /* ---------- el duelo: tarjeta de decisión, aciertos por ronda y barras de tiempo en el mismo eje ---------- */
  const duelBars = [];   // { fill, ms }: todas las barras de tiempo comparten eje para poder compararlas
  let duelAxis = 10000;
  const liveMs = [0, 0];   // lo que lleva cada modelo en su barra de arriba (la ronda en curso o la última)
  const paintBar = (fill, ms) => { fill.style.width = Math.min(100, Math.round(100 * ms / duelAxis)) + "%"; };
  function rescaleBars() {
    duelBars.forEach((b) => paintBar(b.fill, b.ms));
    DUEL_NAMES.forEach((_, i) => paintBar($("duel-fill-" + i), liveMs[i]));
  }
  function addDuelRun(run) {
    const i = duelColumn(run.model);
    if (i < 0) return;
    const state = !run.choice ? "none" : run.correct ? "ok" : "bad";
    const stamp = { none: "SIN JUGADA", ok: "CORRECTO", bad: "INCORRECTO" }[state];
    const why = run.errors && run.errors.length ? run.errors[0].replace(/^\w+:\s*/, "") : "";
    const server = !run.choice ? "" : run.accepted ? " · el servidor la aceptó" : " · el servidor dijo no" + (why ? ": «" + why + "»" : "");
    const fill = el("span", "tbar-fill");
    const kids = [
      el("div", "dcard-head", null, el("span", "dcard-round", "Ronda " + run.round), el("span", "stamp " + state, stamp)),
      el("p", "dcard-move", MOVE_LABEL[run.choice] || run.choice || "—"),
      el("p", "dcard-sub", run.choice ? "pidió " + run.choice + server : "no llegó a pedir ninguna jugada"),
      el("div", "tbar", null, fill),
      el("p", "meta", fmtSecs(run.ms) + (run.tokens ? " · " + run.tokens + " tokens" : "")),
    ];
    $("duel-live-" + i).replaceChildren();
    $("duel-runs-" + i).append(el("li", "run dcard " + (state === "ok" ? "clean" : state === "bad" ? "blocked" : "no_move"), null, ...kids));
    const tick = el("li", "tick " + state, state === "none" ? "–" : state === "ok" ? "✓" : "✗");
    tick.title = "Ronda " + run.round + ": " + stamp.toLowerCase();
    $("duel-ticks-" + i).append(tick);
    duelBars.push({ fill, ms: run.ms });
    duelAxis = Math.max(duelAxis, run.ms);
    liveMs[i] = run.ms;
    rescaleBars();
  }
  function renderDuelReport(report) {
    DUEL_NAMES.forEach((name, i) => {
      const sum = report.summaries.find((x) => x.model === name);
      if (!sum) return;
      const seg = (cls, n) => { const part = el("span", "tl-seg " + cls); part.style.width = Math.round(100 * n / Math.max(1, sum.runs)) + "%"; part.title = n + " " + cls; return part; };
      $("duel-sum-" + i).replaceChildren(
        el("div", "tl-bar", null, seg("read", sum.correct), seg("failed", sum.runs - sum.correct)),
        el("p", "duel-nums", "Eligió la jugada correcta " + sum.correct + " de " + sum.runs + (sum.blocked ? " · el servidor frenó " + sum.blocked : "")),
        el("p", "meta", "≈ " + fmtSecs(sum.avgMs) + " y " + sum.avgTokens + " tokens por jugada"));
    });
    if (report.answer) { $("duel-answer-word").textContent = report.answer; $("duel-answer").hidden = false; }
    $("duel-verdict").textContent = report.interpretation || "";
    $("duel-result").hidden = !report.interpretation;
    $("duel-status").replaceChildren(el("p", "meta", report.rounds + (report.rounds === 1 ? " ronda" : " rondas") + " por modelo. Es una muestra, no una estadística."));
  }
  async function duel() {
    if (busy) return;
    hideNotice();
    busy = true; renderMoves();
    DUEL_NAMES.forEach((_, i) => { $("duel-live-" + i).replaceChildren(); $("duel-runs-" + i).replaceChildren(); $("duel-sum-" + i).replaceChildren(); $("duel-ticks-" + i).replaceChildren(); });
    duelBars.length = 0; duelAxis = 10000; liveMs[0] = liveMs[1] = 0; rescaleBars();
    $("duel-verdict").textContent = "";
    $("duel-result").hidden = true;
    const clock = el("span", "clock", "00:00");
    const note = el("span", "wait-txt", " Los modelos juegan uno tras otro…");
    $("duel-status").replaceChildren(clock, note);
    announce("Duelo en marcha. Puede tardar un par de minutos.");
    const t0 = performance.now();
    const started = [null, null];
    let active = -1;
    DUEL_NAMES.forEach((_, i) => { $("duel-clock-" + i).textContent = "—"; });
    timer = setInterval(() => {
      clock.textContent = fmtClock(Math.round((performance.now() - t0) / 1000));
      if (active >= 0 && started[active] !== null) {
        const elapsed = performance.now() - started[active];
        $("duel-clock-" + active).textContent = fmtClock(Math.round(elapsed / 1000));
        liveMs[active] = elapsed;
        paintBar($("duel-fill-" + active), elapsed);
      }
    }, 500);
    const body = { situation: $("duel-situation").value, rounds: Number($("duel-rounds").value), models: DUEL_NAMES };
    try {
      const report = await stream("/api/arena/duel/stream", body, undefined, (pr) => {
        const i = duelColumn(pr.model);
        if (i < 0) return;
        if (pr.phase === "MODEL") {
          active = i; started[i] = performance.now();
          $("duel-live-" + i).replaceChildren(el("li", "", "Ronda " + pr.round + ": decidiendo…"));
          note.textContent = " " + shortModel(pr.model) + " · ronda " + pr.round + " de " + body.rounds;
        } else if (pr.phase === "TOOL") {
          $("duel-live-" + i).append(el("li", pr.failed ? "fail" : "ok", (pr.failed ? "✗ " : "✓ ") + pr.detail + "() · " + fmtSecs(pr.atMs)));
        }
      }, (name, run) => { if (name === "run") { addDuelRun(run); const i = duelColumn(run.model); if (i >= 0) $("duel-clock-" + i).textContent = fmtSecs(run.ms); } });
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
  Promise.all([pixelate("s-gemma", "svg.sprite-small"), pixelate("s-gemma", "svg.sprite-big"), pixelate("s-player")]).then(() => {
    // Los mismos dibujos de Gemma, en la ficha de cada modelo del duelo.
    ["small", "big"].forEach((kind, i) => {
      const src = $("s-gemma").querySelector && $("s-gemma").querySelector("svg.sprite-" + kind);
      if (src && typeof src.cloneNode === "function") {
        $("duel-sprite-" + i).replaceChildren(src.cloneNode(true));
        $("race-sprite-" + i).replaceChildren(src.cloneNode(true));
        $("react-sprite-" + i).replaceChildren(src.cloneNode(true));
        $("eval-sprite-" + i).replaceChildren(src.cloneNode(true));
      }
    });
  });
  syncModelUI();
  if (servedByBackend) {
    refreshStatus(); refreshScore(); loadSituations(); loadGallery(); loadBenchmarks();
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
