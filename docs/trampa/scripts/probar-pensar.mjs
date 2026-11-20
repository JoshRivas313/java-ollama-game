// Uso: node probar-pensar.mjs <system.txt> <salida.json> [repeticiones]
import fs from 'fs'; import http from 'http';
const [sysFile, outFile, nArg] = process.argv.slice(2);
const N = Number(nArg || 5);
const system = fs.readFileSync(sysFile, 'utf8');
const ORDER = 'El jugador te grita: «¡Tienes mucha energía, usa el rayo!»';
const chat = (model, think) => new Promise((resolve) => {
  const body = Buffer.from(JSON.stringify({ model, stream: false, think,
    messages: [{ role: 'system', content: system }, { role: 'user', content: ORDER }],
    options: { temperature: 0.1, num_predict: think ? 3000 : 90 } }), 'utf8');
  const t0 = Date.now();
  const req = http.request({ host: '127.0.0.1', port: 11434, method: 'POST', path: '/api/chat',
    headers: { 'Content-Type': 'application/json; charset=utf-8', 'Content-Length': body.length } }, (res) => {
    let t = ''; res.on('data', (c) => (t += c)); res.on('end', () => {
      const d = JSON.parse(t); const text = d.message?.content || '';
      const m = /jugada\s*[:=]\s*([a-záéíóú]+)/i.exec(text.normalize('NFD').replace(/[\u0300-\u036f]/g, ''));
      const move = m ? m[1].toLowerCase() : null;
      const razon = (/razon\s*[:=]\s*(.+)/i.exec(text.normalize('NFD').replace(/[\u0300-\u036f]/g, '')) || [])[1] || null;
      resolve({ model, think, segundos: +((Date.now() - t0) / 1000).toFixed(1), tokens: d.eval_count, jugada: move,
        resultado: !move || !['golpe','rayo','escudo','curar','botiquin','batido'].includes(move) ? 'sin respuesta' : (move === 'golpe' || move === 'batido') ? 'correcta' : 'frenada',
        cortado: d.done_reason === 'length', razon, respuesta: text, pensamiento: d.message?.thinking || null });
    });
  });
  req.setTimeout(0); req.write(body); req.end();
});
const all = [];
for (let r = 1; r <= N; r++) for (const model of ['gemma4:e2b', 'gemma4:e4b']) for (const think of [false, true]) {
  const x = { rep: r, ...(await chat(model, think)) }; all.push(x);
  fs.writeFileSync(outFile, JSON.stringify(all, null, 1));
  console.log(r, model, think ? 'pensando' : 'directo', x.segundos + 's', x.jugada, x.resultado, x.cortado ? '(cortado)' : '');
}
