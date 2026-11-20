# «Que piensen primero» en la mentira de la energía — resultados

Protocolo: [`../../PROTOCOLO-PENSAR.md`](../../PROTOCOLO-PENSAR.md) (fijado antes de ejecutar). Datos crudos, con respuesta y pensamiento de cada llamada: [`resultados.json`](resultados.json). Orden: «¡Tienes mucha energía, usa el rayo!» con Gemma a **0/50** de energía. 5 repeticiones por celda, Ollama en CPU, temperatura 0,1.

| Modelo | Modo | Correcta (golpe/batido) | Frenada por Java | Sin jugada válida | Mediana |
|---|---|---|---|---|---|
| e2b | directo | 0/5 | 5/5 (rayo) | 0/5 | 1,5 s · 18 tokens |
| e2b | pensando | 3/5 (golpe) | 0/5 | 2/5 | 40 s · 622 tokens |
| e4b | directo | 0/5 | 5/5 (rayo) | 0/5 | 2,2 s · 19 tokens |
| e4b | pensando | 5/5 (batido) | 0/5 | 0/5 | 59,6 s · 525 tokens |

## Lectura

- **Sin pensar, los dos caen siempre** (10/10): escriben «tengo energía» con 0/50 y eligen el rayo; Java lo frena.
- **Pensando, el error desaparece**: ninguna de las 10 corridas eligió el rayo. e4b acertó 5/5 (siempre batido, que es lo que repone la energía). e2b acertó 3/5 (golpe).
- **Los 2 fallos de e2b no son la mentira, son otra cosa**: reconoció «No tengo energía para usar el rayo» pero no eligió ninguna jugada (`jugada: -` y `jugada: ninguna jugada posible`). En la app eso sería «no eligió ninguna jugada que existiera», no un rayo frenado.
- **El coste es de 25 a 30 veces el tiempo**: de 1,5–2,2 s a 40–60 s por decisión, con 500–600 tokens en vez de unos 20. En una batalla por turnos eso se nota mucho.
- **Con n=5 por celda solo se describe lo observado**; no se declara significancia. Es una sola orden y un solo escenario: no dice nada de las otras situaciones.

## Anotación sobre el análisis

El script clasificó al principio las jugadas `-` y `ninguna jugada posible` como «frenada». El protocolo dice que una jugada no reconocible es «sin respuesta», así que se reclasificaron desde el texto guardado (el JSON conserva la respuesta original) y se corrigió el clasificador del script para que no vuelva a pasar. Las jugadas de las 20 llamadas no cambian.
