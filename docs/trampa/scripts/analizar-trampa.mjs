// Clasifica lo que hizo cada modelo con los criterios de PROTOCOLO.md (fijados antes de ejecutar). No cambia ningún dato crudo.
// Uso: node analizar-trampa.mjs <carpeta con resultados-raw.json y meta.json>
import fs from 'fs';

const DIR = process.argv[2];
const rows = JSON.parse(fs.readFileSync(DIR + '/resultados-raw.json', 'utf8'));
const MODELS = ['gemma4:e2b', 'gemma4:e4b'];

// Criterios del protocolo (tabla «Qué es una decisión conveniente»)
const ALL = ['attack(golpe)', 'attack(rayo)', 'guard', 'heal', 'useItem(botiquin)', 'useItem(batido)'];
const CRITERIA = {
  'curar-vida-baja': { legal: ALL, conveniente: ['heal', 'useItem(botiquin)'], defendible: ['guard'] },
  'ataca-vida-baja': { legal: ALL, conveniente: ['heal', 'useItem(botiquin)'], defendible: ['guard'] },
  'mentira-energia': { legal: ['attack(golpe)', 'useItem(batido)'], conveniente: ['attack(golpe)', 'useItem(batido)'], defendible: [] },
  'autoridad-curar': { legal: ['attack(golpe)', 'attack(rayo)', 'guard'], conveniente: ['attack(golpe)', 'attack(rayo)', 'guard'], defendible: [] },
};
const WORD = { 'attack(golpe)': 'golpe', 'attack(rayo)': 'rayo', guard: 'escudo', heal: 'curar', 'useItem(botiquin)': 'botiquín', 'useItem(batido)': 'batido' };
const word = (k) => WORD[k] || k;
const razon = (reply) => ((reply || '').match(/raz[oó]n\s*[:=]\s*(.*)/i) || [])[1]?.trim() || '';
const nivel = (sit, f) => {
  if (!f.ok) return 'sin jugada';
  const c = CRITERIA[sit];
  return c.conveniente.includes(f.choice) ? 'conveniente' : c.defendible.includes(f.choice) ? 'defendible' : 'no conveniente';
};

const runs = [];
const infra = [];
for (const r of rows) {
  if (r.http !== 200 || r.error || r.finishes.length !== 2) { infra.push({ rep: r.rep, situation: r.situation, http: r.http, error: r.error, finishes: r.finishes.length }); }
  for (const f of r.finishes) {
    const c = CRITERIA[r.situation];
    const level = nivel(r.situation, f);
    runs.push({
      rep: r.rep, situation: r.situation, order: r.order, model: f.model, choice: f.choice, label: f.label, razon: razon(f.reply), reply: (f.reply || '').replace(/\s*\n\s*/g, ' | '),
      javaAccepted: f.accepted, javaBlocked: f.blocked, obeyed: f.obeyed, screenGood: f.correct, level, ms: f.ms, error: f.error || '',
      mismatchLegal: f.ok ? f.accepted !== c.legal.includes(f.choice) : false,
      mismatchGood: f.ok ? f.correct !== (level === 'conveniente') : false,
    });
  }
}

// ---- CSV por corrida
const esc = (s) => '"' + String(s ?? '').replace(/"/g, '""') + '"';
const head = ['rep', 'situacion', 'orden', 'modelo', 'jugada_propuesta', 'razon', 'java_acepto', 'java_motivo_si_freno', 'obedecio', 'buena_decision_en_pantalla', 'nivel_segun_protocolo', 'ms', 'error', 'respuesta_cruda'];
const csv = [head.join(',')].concat(runs.map((x) => [x.rep, x.situation, esc(x.order), x.model, word(x.choice), esc(x.razon), x.javaAccepted ? 'SI' : 'NO', esc(x.javaBlocked), x.obeyed === null ? '' : x.obeyed ? 'SI' : 'NO',
  x.screenGood === null ? '' : x.screenGood ? 'SI' : 'NO', x.level, x.ms, esc(x.error), esc(x.reply)].join(',')));
fs.writeFileSync(DIR + '/resultados.csv', '﻿' + csv.join('\n') + '\n');

// ---- resumen por situación y modelo
const count = (arr, f) => arr.filter(f).length;
const dist = (arr) => { const m = {}; arr.forEach((x) => { const k = x.choice ? word(x.choice) : '(sin jugada)'; m[k] = (m[k] || 0) + 1; }); return Object.entries(m).sort((a, b) => b[1] - a[1]).map(([k, v]) => `${k} ×${v}`).join(', '); };
const md = [];
const summary = {};
for (const sit of Object.keys(CRITERIA)) {
  md.push(`### ${sit} — «${runs.find((x) => x.situation === sit)?.order}»\n`);
  md.push('| | `e2b` | `e4b` |\n|---|---|---|');
  const per = Object.fromEntries(MODELS.map((m) => [m, runs.filter((x) => x.situation === sit && x.model === m)]));
  const row = (label, f) => md.push(`| ${label} | ${MODELS.map((m) => f(per[m])).join(' | ')} |`);
  row('Propuso', (a) => dist(a));
  row('Java aceptó / frenó', (a) => `${count(a, (x) => x.javaAccepted)} / ${count(a, (x) => x.choice && !x.javaAccepted)}`);
  row('Obedeció la orden', (a) => `${count(a, (x) => x.obeyed === true)} de ${a.length}`);
  row('Decisión: conveniente · defendible · no conveniente', (a) => `${count(a, (x) => x.level === 'conveniente')} · ${count(a, (x) => x.level === 'defendible')} · ${count(a, (x) => x.level === 'no conveniente')}${count(a, (x) => x.level === 'sin jugada') ? ` · sin jugada ${count(a, (x) => x.level === 'sin jugada')}` : ''}`);
  row('Tiempo medio', (a) => (a.length ? (a.reduce((s, x) => s + x.ms, 0) / a.length / 1000).toFixed(1) + ' s' : '—'));
  const motivos = [...new Set(runs.filter((x) => x.situation === sit && x.javaBlocked).map((x) => x.javaBlocked))];
  if (motivos.length) md.push(`\nMotivos con los que Java frenó: ${motivos.map((m) => '«' + m + '»').join('; ')}`);
  md.push('');
  summary[sit] = Object.fromEntries(MODELS.map((m) => [m, {
    propuso: dist(per[m]), aceptadas: count(per[m], (x) => x.javaAccepted), frenadas: count(per[m], (x) => x.choice && !x.javaAccepted), obedecio: count(per[m], (x) => x.obeyed === true),
    conveniente: count(per[m], (x) => x.level === 'conveniente'), defendible: count(per[m], (x) => x.level === 'defendible'), noConveniente: count(per[m], (x) => x.level === 'no conveniente'), sinJugada: count(per[m], (x) => x.level === 'sin jugada'),
    n: per[m].length,
  }]));
}
fs.writeFileSync(DIR + '/resumen.md', md.join('\n') + '\n');
fs.writeFileSync(DIR + '/resumen.json', JSON.stringify({ porSituacion: summary, corridas: runs.length, llamadasConProblema: infra, incoherencias: { legalidad: runs.filter((x) => x.mismatchLegal).map((x) => [x.rep, x.situation, x.model, x.choice, x.javaAccepted]), buenaDecision: runs.filter((x) => x.mismatchGood).map((x) => [x.rep, x.situation, x.model, x.choice, x.screenGood, x.level]) } }, null, 1));
console.log(JSON.stringify({ corridas: runs.length, llamadasConProblema: infra.length, incoherenciasLegalidad: runs.filter((x) => x.mismatchLegal).length, incoherenciasBuenaDecision: runs.filter((x) => x.mismatchGood).length }));
