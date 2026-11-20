// Ejecuta la evaluacion por defecto de la Arena tal cual (sin tocar casos, prompts ni criterios) y guarda la respuesta cruda.
import http from 'http';
import fs from 'fs';

const OUT = process.argv[2];
const ARENA = { host: '127.0.0.1', port: 8081 };
const OLLAMA = { host: '127.0.0.1', port: 11434 };

function call(target, method, path, body) {
  return new Promise((resolve, reject) => {
    const data = body ? Buffer.from(JSON.stringify(body), 'utf8') : null;
    const req = http.request({ ...target, method, path, headers: data ? { 'Content-Type': 'application/json; charset=utf-8', 'Content-Length': data.length } : {} }, (res) => {
      const chunks = [];
      res.on('data', (c) => chunks.push(c));
      res.on('end', () => resolve({ status: res.statusCode, text: Buffer.concat(chunks).toString('utf8') }));
    });
    req.setTimeout(0);
    req.on('error', reject);
    if (data) req.write(data);
    req.end();
  });
}
const now = () => new Date().toISOString();
const log = (m) => { fs.appendFileSync(OUT + '/progreso.log', now() + ' ' + m + '\n'); };

const meta = { inicio: now(), arena: 'http://127.0.0.1:8081', ollama: 'http://127.0.0.1:11434' };
meta.ollamaVersion = JSON.parse((await call(OLLAMA, 'GET', '/api/version')).text).version;
meta.casosPorDefecto = JSON.parse((await call(ARENA, 'GET', '/api/agent/evaluate/cases')).text);
meta.ollamaPsAntes = JSON.parse((await call(OLLAMA, 'GET', '/api/ps')).text).models.map((m) => ({ name: m.name, sizeBytes: m.size, vramBytes: m.size_vram }));
log('meta lista; ollama ' + meta.ollamaVersion);

// Calentamiento por la misma ruta que una jugada real (caso propio => NO se guarda como medicion y NO cuenta en los resultados).
const warm = [];
for (const model of ['gemma4:e2b', 'gemma4:e4b']) {
  const c = meta.casosPorDefecto[0];
  const t0 = Date.now();
  const r = await call(ARENA, 'POST', '/api/agent/evaluate', { models: [model], runs: 1, cases: [{ name: 'calentamiento', prompt: c.prompt, expectedTools: c.expectedTools, scenario: c.scenario }] });
  warm.push({ model, status: r.status, ms: Date.now() - t0, body: r.status === 200 ? JSON.parse(r.text) : r.text.slice(0, 500) });
  log('calentamiento ' + model + ' http ' + r.status + ' ' + (Date.now() - t0) + ' ms');
}
fs.writeFileSync(OUT + '/calentamiento-raw.json', JSON.stringify(warm, null, 1));

// Evaluacion completa: casos por defecto, 5 repeticiones, los dos modelos, exactamente la peticion documentada en MEDICION.md.
const request = { models: ['gemma4:e2b', 'gemma4:e4b'], runs: 5 };
meta.peticion = request;
meta.inicioEvaluacion = now();
log('evaluacion completa: inicio');
const t0 = Date.now();
const r = await call(ARENA, 'POST', '/api/agent/evaluate', request);
meta.finEvaluacion = now();
meta.duracionMs = Date.now() - t0;
meta.http = r.status;
fs.writeFileSync(OUT + '/resultados-raw.json', r.text);
meta.ollamaPsDespues = JSON.parse((await call(OLLAMA, 'GET', '/api/ps')).text).models.map((m) => ({ name: m.name, sizeBytes: m.size, vramBytes: m.size_vram }));
fs.writeFileSync(OUT + '/meta.json', JSON.stringify(meta, null, 1));
log('evaluacion completa: fin http ' + r.status + ' en ' + Math.round(meta.duracionMs / 1000) + ' s');
