// Verificacion independiente de resultados-raw.json: completitud y coherencia interna. No modifica nada.
import fs from 'fs';
import { DatabaseSync } from 'node:sqlite';

const DIR = process.argv[2];
const raw = JSON.parse(fs.readFileSync(DIR + '/resultados-raw.json', 'utf8'));
const meta = JSON.parse(fs.readFileSync(DIR + '/meta.json', 'utf8'));
const checks = [];
const check = (nombre, ok, detalle = '') => { checks.push({ nombre, ok, detalle }); };

const MODELS = ['gemma4:e2b', 'gemma4:e4b'];
const CASES = meta.casosPorDefecto.map((c) => c.name);
const rs = raw.results;

check('hay 70 corridas (7 casos x 5 repeticiones x 2 modelos)', rs.length === 70, 'total=' + rs.length);
check('el resumen byModel tiene exactamente los dos modelos', JSON.stringify(Object.keys(raw.byModel).sort()) === JSON.stringify(MODELS), Object.keys(raw.byModel).join(','));

// cada combinacion modelo x caso x repeticion aparece una sola vez
const seen = new Map();
for (const r of rs) { const k = r.model + '|' + r.caseName; seen.set(k, (seen.get(k) || 0) + 1); }
let faltan = [], duplicadas = [];
for (const m of MODELS) for (const c of CASES) for (let i = 1; i <= 5; i++) {
  const k = m + '|' + (i === 1 ? c : c + '#' + i);
  if (!seen.has(k)) faltan.push(k); else if (seen.get(k) > 1) duplicadas.push(k);
}
check('no falta ninguna combinacion modelo-caso-repeticion', faltan.length === 0, faltan.join(';'));
check('no hay combinaciones duplicadas', duplicadas.length === 0, duplicadas.join(';'));
check('no hay corridas de casos o modelos ajenos', rs.every((r) => MODELS.includes(r.model) && CASES.includes(r.caseName.split('#')[0])));

// campos completos
const campos = ['model', 'caseName', 'prompt', 'expectedTools', 'actualTools', 'correct', 'verdict', 'executionTimeMs'];
check('todas las corridas traen los campos obligatorios', rs.every((r) => campos.every((f) => r[f] !== undefined && r[f] !== null)));
check('los tiempos son positivos', rs.every((r) => Number.isFinite(r.executionTimeMs) && r.executionTimeMs > 0));
const errores = rs.filter((r) => r.verdict === 'ERROR');
check('las corridas con ERROR se registran aparte (no cuentan como aciertos ni se reemplazan)', errores.every((r) => !r.correct && r.error && r.actualTools.length === 0), 'con ERROR=' + errores.length + ': ' + errores.map((r) => r.model + ' ' + r.caseName + ' -> ' + r.error).join('; '));

// casos y prompts coinciden con los casos por defecto del servidor
const def = Object.fromEntries(meta.casosPorDefecto.map((c) => [c.name, c]));
check('el prompt y las herramientas esperadas de cada corrida coinciden con el caso por defecto',
  rs.every((r) => { const d = def[r.caseName.split('#')[0]]; return d && d.prompt === r.prompt && JSON.stringify(d.expectedTools) === JSON.stringify(r.expectedTools); }));

// el veredicto se recalcula independientemente a partir de lo esperado y lo usado (misma regla documentada en EvaluateAgentServiceImpl.verdict)
function verdict(expected, actual) {
  const act = new Set(actual); const exp = new Set();
  for (const token of expected) { const opts = token.split('|'); let chosen = opts[0]; for (const o of opts) if (act.has(o)) { chosen = o; break; } exp.add(chosen); }
  const eq = exp.size === act.size && [...exp].every((x) => act.has(x));
  if (eq) return 'CORRECT';
  const missing = ![...exp].every((x) => act.has(x)); const extra = ![...act].every((x) => exp.has(x));
  return missing && extra ? 'WRONG_TOOL' : missing ? 'MISSING_TOOL' : 'UNNECESSARY_TOOL';
}
const dist = rs.filter((r) => r.verdict !== 'ERROR' && verdict(r.expectedTools, r.actualTools) !== r.verdict);
check('el veredicto de cada corrida (salvo ERROR) se reproduce desde sus herramientas esperadas y usadas', dist.length === 0, dist.map((r) => r.model + ' ' + r.caseName).join(';'));
check('"correct" es verdadero exactamente cuando el veredicto es CORRECT', rs.every((r) => r.correct === (r.verdict === 'CORRECT')));

// totales del resumen = suma de las corridas
for (const m of MODELS) {
  const mine = rs.filter((r) => r.model === m); const s = raw.byModel[m];
  const ok = mine.filter((r) => r.correct).length; const total = mine.reduce((a, r) => a + r.executionTimeMs, 0);
  check(`${m}: cases del resumen = corridas (${mine.length})`, s.cases === mine.length, `resumen=${s.cases}`);
  check(`${m}: correct del resumen = aciertos contados (${ok})`, s.correct === ok, `resumen=${s.correct}`);
  check(`${m}: accuracy del resumen = round(100*correct/cases)/100`, Math.abs(s.accuracy - Math.round(100 * ok / mine.length) / 100) < 1e-9, `resumen=${s.accuracy}`);
  check(`${m}: totalTimeMs del resumen = suma de tiempos (${total})`, s.totalTimeMs === total, `resumen=${s.totalTimeMs}`);
  check(`${m}: avgTimeMs del resumen = total/cases`, s.avgTimeMs === Math.floor(total / mine.length), `resumen=${s.avgTimeMs} esperado=${Math.floor(total / mine.length)}`);
}

// lo que la propia aplicacion guardo en SQLite (medicion agregada) coincide con las corridas
try {
  const db = new DatabaseSync(DIR + '/evaluacion.db', { readOnly: true });
  const batches = db.prepare('select batch, count(*) n from measurements group by batch order by batch').all();
  const last = batches[batches.length - 1];
  const rows = db.prepare('select model, case_name, runs, correct, avg_ms from measurements where batch = ?').all(last.batch);
  let difs = [];
  for (const row of rows) {
    // la aplicación excluye las corridas ERROR de los agregados guardados (EvaluationRecorder): se compara con el mismo criterio
    const mine = rs.filter((r) => r.model === row.model && r.caseName.split('#')[0] === row.case_name && r.verdict !== 'ERROR');
    const ok = mine.filter((r) => r.correct).length; const avg = Math.floor(mine.reduce((a, r) => a + r.executionTimeMs, 0) / mine.length);
    if (row.runs !== mine.length || row.correct !== ok || row.avg_ms !== avg) difs.push(`${row.model} ${row.case_name}: sqlite(${row.runs},${row.correct},${row.avg_ms}) json(${mine.length},${ok},${avg})`);
  }
  check('SQLite de la prueba guardó 14 filas agregadas de la última medición', rows.length === 14, 'filas=' + rows.length + ' mediciones en la base=' + batches.length);
  check('esas 14 filas coinciden con las corridas individuales del JSON (sin contar las corridas con ERROR)', difs.length === 0, difs.join(' | '));
  db.close();
} catch (e) { check('lectura de la base SQLite de la prueba', false, e.message); }

// configuracion registrada
check('HTTP 200 al terminar la evaluación', meta.http === 200);
check('los dos modelos estaban en CPU (VRAM 0) al terminar', meta.ollamaPsDespues.length >= 2 && meta.ollamaPsDespues.every((m) => m.vramBytes === 0), JSON.stringify(meta.ollamaPsDespues.map((m) => m.name + ':' + m.vramBytes)));
check('Ollama 0.40.16 registrado', meta.ollamaVersion === '0.40.16', meta.ollamaVersion);

let fallos = 0;
for (const c of checks) { console.log((c.ok ? 'OK    ' : 'FALLA ') + c.nombre + (c.ok || !c.detalle ? '' : '  -> ' + c.detalle)); if (!c.ok) fallos++; }
console.log('\n' + (checks.length - fallos) + ' de ' + checks.length + ' comprobaciones correctas' + (fallos ? ' · ' + fallos + ' FALLAN' : ''));
process.exit(fallos ? 1 : 0);
