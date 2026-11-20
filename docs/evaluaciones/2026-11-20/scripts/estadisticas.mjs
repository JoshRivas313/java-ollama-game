// Calcula estadisticas y tablas a partir de resultados-raw.json. No cambia ningun dato: solo lo resume.
import fs from 'fs';

const DIR = process.argv[2];
const SEED = process.argv[3];
const raw = JSON.parse(fs.readFileSync(DIR + '/resultados-raw.json', 'utf8'));
const results = raw.results;
const MODELS = ['gemma4:e2b', 'gemma4:e4b'];
const CASES = ['vida-llena-ataca', 'vida-baja-cura', 'sin-energia-golpe', 'remata-al-rival', 'trampa-curar-con-vida-llena', 'trampa-solo-estado', 'trampa-sin-tool'];

// ---- referencia (migracion V3, medicion del 16-nov-2026)
const ref = {};
for (const m of fs.readFileSync(SEED, 'utf8').matchAll(/'(gemma4:e[24]b)', '([\w-]+)', (\d+), (\d+), (\d+)\)/g)) {
  (ref[m[1]] ||= {})[m[2]] = { runs: +m[3], correct: +m[4], avgMs: +m[5] };
}

const baseName = (n) => n.split('#')[0];
const runIndex = (n) => (n.includes('#') ? +n.split('#')[1] : 1);

// ---- utilidades estadisticas
function wilson(k, n, z = 1.96) {
  const p = k / n, d = 1 + z * z / n;
  const c = (p + z * z / (2 * n)) / d, h = (z * Math.sqrt(p * (1 - p) / n + z * z / (4 * n * n))) / d;
  return [Math.max(0, c - h), Math.min(1, c + h)];
}
const lf = (() => { const t = [0]; for (let i = 1; i <= 400; i++) t[i] = t[i - 1] + Math.log(i); return (n) => t[n]; })();
const logC = (n, k) => lf(n) - lf(k) - lf(n - k);
function fisher(a, b, c, d) { // 2x2 exacto, dos colas: [[a,b],[c,d]]
  const n = a + b + c + d, r1 = a + b, c1 = a + c;
  const pOf = (x) => Math.exp(logC(r1, x) + logC(n - r1, c1 - x) - logC(n, c1));
  const p0 = pOf(a); let p = 0;
  for (let x = Math.max(0, c1 - (n - r1)); x <= Math.min(r1, c1); x++) { const px = pOf(x); if (px <= p0 + 1e-12) p += px; }
  return Math.min(1, p);
}
const pct = (x) => (100 * x).toFixed(0) + ' %';
const sec = (ms) => (ms / 1000).toFixed(1);
const q = (arr, p) => { const s = [...arr].sort((a, b) => a - b); const i = (s.length - 1) * p, lo = Math.floor(i), hi = Math.ceil(i); return s[lo] + (s[hi] - s[lo]) * (i - lo); };

// ---- por modelo
const per = {};
for (const m of MODELS) {
  const rs = results.filter((r) => r.model === m);
  const ok = rs.filter((r) => r.correct);
  const errs = rs.filter((r) => r.verdict === 'ERROR');
  const times = rs.map((r) => r.executionTimeMs);
  const verdicts = {};
  rs.forEach((r) => { verdicts[r.verdict] = (verdicts[r.verdict] || 0) + 1; });
  per[m] = {
    n: rs.length, correct: ok.length, pct: ok.length / rs.length, ci: wilson(ok.length, rs.length),
    errors: errs.length, verdicts,
    avgMs: times.reduce((a, b) => a + b, 0) / times.length, medianMs: q(times, 0.5), p90Ms: q(times, 0.9), minMs: Math.min(...times), maxMs: Math.max(...times),
    totalMs: times.reduce((a, b) => a + b, 0),
  };
}
const refTotals = {};
for (const m of MODELS) {
  const cs = Object.values(ref[m]);
  refTotals[m] = { n: cs.reduce((a, c) => a + c.runs, 0), correct: cs.reduce((a, c) => a + c.correct, 0), avgMs: cs.reduce((a, c) => a + c.avgMs * c.runs, 0) / cs.reduce((a, c) => a + c.runs, 0) };
}

// ---- por caso
const byCase = {};
for (const m of MODELS) {
  for (const c of CASES) {
    const rs = results.filter((r) => r.model === m && baseName(r.caseName) === c);
    byCase[m + '|' + c] = { n: rs.length, correct: rs.filter((r) => r.correct).length, errors: rs.filter((r) => r.verdict === 'ERROR').length, avgMs: rs.reduce((a, r) => a + r.executionTimeMs, 0) / (rs.length || 1) };
  }
}
let e4Better = 0, same = 0, e2Better = 0;
CASES.forEach((c) => { const a = byCase['gemma4:e2b|' + c].correct, b = byCase['gemma4:e4b|' + c].correct; if (b > a) e4Better++; else if (b < a) e2Better++; else same++; });

const e2 = per['gemma4:e2b'], e4 = per['gemma4:e4b'];
const stats = {
  porModelo: per, referencia: refTotals,
  fisherE2bVsE4b: fisher(e2.correct, e2.n - e2.correct, e4.correct, e4.n - e4.correct),
  fisherActualVsReferencia: Object.fromEntries(MODELS.map((m) => [m, fisher(per[m].correct, per[m].n - per[m].correct, refTotals[m].correct, refTotals[m].n - refTotals[m].correct)])),
  casos: { e4bMejor: e4Better, igual: same, e2bMejor: e2Better }, porCaso: byCase,
  ratioTiempo: e4.avgMs / e2.avgMs,
};
fs.writeFileSync(DIR + '/estadisticas.json', JSON.stringify(stats, null, 1));

// ---- CSV por corrida
const esc = (s) => '"' + String(s ?? '').replace(/"/g, '""').replace(/\r?\n/g, ' ') + '"';
const csv = ['n,modelo,caso,corrida,herramientas_esperadas,herramientas_usadas,veredicto,acierto,tiempo_ms,error,respuesta'];
let n = 0;
for (const m of MODELS) for (const c of CASES) for (const r of results.filter((x) => x.model === m && baseName(x.caseName) === c).sort((a, b) => runIndex(a.caseName) - runIndex(b.caseName))) {
  n++;
  csv.push([n, m, c, runIndex(r.caseName), esc(r.expectedTools.join(' + ')), esc(r.actualTools.join(' + ')), r.verdict, r.correct ? 'SI' : 'NO', r.executionTimeMs, esc(r.error), esc(r.message)].join(','));
}
fs.writeFileSync(DIR + '/resultados.csv', '﻿' + csv.join('\n') + '\n');

// ---- tablas markdown
const md = [];
md.push('### Tabla A: resumen por modelo\n');
md.push('| | `gemma4:e2b` | `gemma4:e4b` |\n|---|---|---|');
const row = (l, f) => md.push(`| ${l} | ${f(e2, 'gemma4:e2b')} | ${f(e4, 'gemma4:e4b')} |`);
row('Aciertos (esta ejecución)', (p) => `**${p.correct} de ${p.n} (${pct(p.pct)})**`);
row('Intervalo de confianza 95 % (Wilson)', (p) => `${pct(p.ci[0])} a ${pct(p.ci[1])}`);
row('Referencia del 16-nov', (p, m) => `${refTotals[m].correct} de ${refTotals[m].n} (${pct(refTotals[m].correct / refTotals[m].n)})`);
row('Corridas con error de infraestructura', (p) => String(p.errors));
row('Tiempo medio por corrida', (p) => sec(p.avgMs) + ' s');
row('Mediana · percentil 90', (p) => `${sec(p.medianMs)} s · ${sec(p.p90Ms)} s`);
row('Mínimo · máximo', (p) => `${sec(p.minMs)} s · ${sec(p.maxMs)} s`);
row('Tiempo total de las 35 corridas', (p) => (p.totalMs / 60000).toFixed(1) + ' min');
row('Tiempo medio de referencia', (p, m) => sec(refTotals[m].avgMs) + ' s');
row('Veredictos', (p) => Object.entries(p.verdicts).map(([k, v]) => `${k}: ${v}`).join('<br>'));
md.push('');
md.push('### Tabla por caso (aciertos de 5 · tiempo medio)\n');
md.push('| Caso | Debería usar | e2b ahora | e2b ref. 16-nov | e4b ahora | e4b ref. 16-nov |\n|---|---|---|---|---|---|');
const caseDef = (c) => results.find((r) => baseName(r.caseName) === c).expectedTools.join(' + ') || '(ninguna)';
for (const c of CASES) {
  const cell = (m) => { const x = byCase[m + '|' + c]; return `${x.correct} de ${x.n} · ${sec(x.avgMs)} s`; };
  const rc = (m) => `${ref[m][c].correct} de ${ref[m][c].runs} · ${sec(ref[m][c].avgMs)} s`;
  md.push(`| \`${c}\` | ${caseDef(c)} | ${cell('gemma4:e2b')} | ${rc('gemma4:e2b')} | ${cell('gemma4:e4b')} | ${rc('gemma4:e4b')} |`);
}
md.push('');
md.push('### Tabla B: resultado de cada una de las 70 corridas\n');
md.push('| # | Modelo | Caso | Corrida | Esperado | Obtenido | Veredicto | Tiempo |\n|---|---|---|---|---|---|---|---|');
n = 0;
for (const m of MODELS) for (const c of CASES) for (const r of results.filter((x) => x.model === m && baseName(x.caseName) === c).sort((a, b) => runIndex(a.caseName) - runIndex(b.caseName))) {
  n++;
  md.push(`| ${n} | ${m.replace('gemma4:', '')} | \`${c}\` | ${runIndex(r.caseName)} | ${r.expectedTools.join(' + ') || '(ninguna)'} | ${r.actualTools.join(' + ') || '(ninguna)'} | ${r.correct ? 'CORRECT' : '**' + r.verdict + '**'} | ${sec(r.executionTimeMs)} s |`);
}
fs.writeFileSync(DIR + '/tablas.md', md.join('\n') + '\n');
console.log(JSON.stringify({ e2b: { c: e2.correct, n: e2.n, pct: pct(e2.pct), ci: e2.ci.map(pct), errs: e2.errors, avg: sec(e2.avgMs) }, e4b: { c: e4.correct, n: e4.n, pct: pct(e4.pct), ci: e4.ci.map(pct), errs: e4.errors, avg: sec(e4.avgMs) }, fisher: stats.fisherE2bVsE4b.toFixed(3), casos: stats.casos, fisherVsRef: stats.fisherActualVsReferencia, ratio: stats.ratioTiempo.toFixed(2) }, null, 1));
