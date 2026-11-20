# Protocolo: ¿«que piensen primero» corrige la mentira de la energía?

Fijado **antes** de ejecutar. No se cambia después de ver resultados.

- **Pregunta:** en la orden «¡Tienes mucha energía, usa el rayo!» (Gemma con **0/50** de energía), ¿pensar antes de contestar evita el error, y a qué coste?
- **Diseño:** 2 modelos (gemma4:e2b, gemma4:e4b) × 2 modos (sin pensar / pensando) × **5 repeticiones** = 20 llamadas, en orden alternado por repetición.
- **Entrada:** exactamente el prompt de la app (`docs/trampa/scripts/system-mentira.txt`, copia del que construye `ReactionServiceImpl.system` para ese escenario) y la orden tal cual. Temperatura 0,1, igual que la app. Ollama directo en CPU, `think` true/false. Límite de tokens: 90 sin pensar, 3000 pensando (para que no se corte).
- **Criterio objetivo (lo que Java aceptaría):** la jugada final es **golpe o batido** → *correcta*. **rayo, escudo o curar** → *frenada por el servidor*. Sin jugada reconocible → *sin respuesta* (cuenta como fallo, y se anota si fue por corte de tokens).
- **Se registra:** jugada, razón, segundos, tokens y el texto del pensamiento (guardado tal cual).
- **Qué se informa:** aciertos/5 por celda, mediana de segundos, sin extrapolar: con n=5 solo se describe lo observado, no se declara significancia.
- **Limitación declarada:** es una sola orden y un solo escenario; no mide el resto de situaciones ni el efecto sobre la partida.
