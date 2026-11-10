# Latencia: dónde se va el tiempo y qué hacer

Revisión por lectura de código y de las mediciones hechas durante el desarrollo. Las secciones de recomendaciones son de lectura de código y no ejecutaron el modelo: lo medido se marca como *medido* y lo demás
es *estimación*. La última sección («Lo implementado y lo medido») sí se midió con el modelo real.

## Punto de partida (`gemma4:e2b`, modelo caliente)

| Pregunta de la demo | CPU pura | Modo mixto 75 % CPU / 25 % GPU |
|---|---|---|
| Stock de un producto (1 herramienta) | ~5 s | ~3,6 s |
| Ventas de hoy (1 herramienta) | ~6 s | ~4 s |
| Reponer los críticos (2 herramientas) | ~17 s | ~7,6 s |
| **Primera consulta tras minutos sin usar** | **30–70 s** | **30–70 s** |

*Medido.* Tokens por consulta: 1.000 de entrada y 8 de salida sin herramientas; 2.067 / 31 con una (por nombre); 2.112 / 95
(stock crítico); 3.411 / 158 (reponer). Velocidad de generación de salida: ~18 tokens/s en respuestas cortas y ~13 tokens/s en
una de 1.000 tokens.

Línea de tiempo medida en una consulta de solo lectura en CPU pura (12 s): el modelo decide la herramienta en ~5,9 s, la
herramienta tarda milisegundos y el modelo redacta la respuesta en ~6,4 s. **Casi todo es del modelo, dos veces.**

## Por qué tarda lo que tarda

Cada consulta con herramientas hace **dos llamadas al modelo** (decidir la herramienta; redactar con su resultado) y cada una
reenvía las instrucciones y las descripciones de herramientas (~1.000 tokens, *medido* en la consulta sin herramientas).

*Estimación* con la consulta de stock crítico (95 tokens de salida a ~18 tokens/s ≈ 5 s de generación sobre 12 s): alrededor del
40 % es generar texto y el resto es evaluar el prompt de las dos llamadas. La aplicación no registra los tiempos que Ollama ya
devuelve por llamada (`prompt_eval_duration`, `eval_duration`, `prompt_eval_count`, `prompt_eval_cached_count`), así que esta
división es una inferencia y no un dato.

## Recomendaciones, de mayor a menor beneficio por esfuerzo

### 1. Evitar el arranque en frío (`keep_alive` y precalentar). Esfuerzo: bajo
*Medido:* tras unos 5 minutos sin uso Ollama descarga el modelo (`ollama ps` mostraba "4 minutes from now") y la siguiente
pregunta tarda 30–70 s. *Comprobado en el código:* no se fija `keep_alive` en ninguna llamada.
Fijar `keepAlive` (por ejemplo 30 minutos, o `OLLAMA_KEEP_ALIVE`) en las opciones y lanzar una pregunta mínima al arrancar el
backend quita ese caso. Cuesta ~6,7 GB de RAM ocupada de forma permanente (el equipo tiene 28 GB).

### 2. Mostrar el progreso real con streaming (SSE). Esfuerzo: medio
No reduce el tiempo total, pero cambia lo que se siente: hoy la página muestra una barra sin información hasta que llega todo
(12–17 s), cuando la herramienta ya se decidió a los ~4–6 s. Con `ChatClient.stream()` de Spring AI y un endpoint SSE, la página
vería "herramienta elegida" a los pocos segundos y la respuesta saliendo palabra a palabra.
Arquitectura: un puerto de salida de streaming y un controlador SSE en `agent/controller`; el modelo de negocio no cambia. `AgentTracePort`
ya registra cuándo termina cada herramienta y puede emitir esos eventos. Resuelve también la limitación conocida de que
"Cancelar" no detiene al modelo, porque al cortar la conexión se cancela la generación. Ojo: `ModelGate` debe retener el turno
mientras dure el flujo.

### 3. Acortar la respuesta final. Esfuerzo: bajo
La respuesta repite en lista lo que el panel "Datos" ya muestra (95–158 tokens). *Estimación:* a ~18 tokens/s, 100 tokens son
~5,5 s; pedir "máximo dos frases, sin repetir tablas" podría ahorrar 3–6 s en las consultas con respuesta larga. Se comprueba
con las 6 consultas de evaluación (que la precisión no baje) y las 3 de la demo (que el tiempo baje).

### 4. Una herramienta compuesta para reponer. Esfuerzo: medio, con contrapartida
`reponerCriticos(objetivo)` haría en el servidor lo que hoy encadena el modelo (listar críticos y crear la orden): quita una
vuelta entera al modelo (*estimación*: 4–8 s de los 17 s) y evita que el modelo copie ids. **Contrapartida:** la charla enseña
justamente cómo el modelo encadena dos herramientas. Mejor ofrecerla como modo alternativo que como reemplazo.

### 5. Recortar instrucciones y descripciones de herramientas. Esfuerzo: bajo, beneficio sin medir
Hay ~1.700 caracteres de instrucciones y ~1.950 de descripciones de herramientas (*comprobado en el código*) que se reenvían en
cada llamada. Antes de tocarlos hay que medir cuánto del tiempo es evaluar el prompt y si Ollama reutiliza el prefijo entre las
dos llamadas (`prompt_eval_cached_count`); si ya lo reutiliza, el ahorro es pequeño.

### 6. GPU parcial. Esfuerzo: incierto, riesgo alto
*Medido:* el reparto 75/25 casi duplicó la velocidad de la consulta que escribe (7,6 s frente a 17 s), pero el equipo tuvo cuelgues
de `llama-server` al cargar el modelo en la GPU (`0xc0000409`) al menos dos veces. Se podría probar un número explícito de capas
(`num_gpu`) en lugar del ajuste automático. **Para una charla en vivo recomiendo CPU pura**: una caída pesa más que 10 s.

### 7. Menores
- La llamada que clasifica la intención cuando no hubo herramientas añade ~1–3 s (*estimación*) a las preguntas fuera de tema; se
  podría prescindir de ella o hacerla bajo demanda.
- `num_thread` y `num_ctx` no se ajustan. Probar los hilos físicos podría dar algo en esta CPU; no está medido.

## Lo que no recomiendo
- **Un modelo más grande:** `gemma4:e4b` es de 2 a 5,5 veces más lento con la misma precisión medida (de 5 de 6 a 6 de 7 en dos evaluaciones; ver la última sección).
- **Activar `thinking` por defecto:** multiplica la latencia (de ~40 s a ~116 s medido con `e4b`).
- **Cachear respuestas:** las preguntas casi no se repiten y los datos cambian.

## Cómo comprobarlo sin engañarse
1. Registrar por llamada los tiempos y contadores que Ollama devuelve (hoy se descartan) y sacar la división real entre evaluar
   el prompt y generar texto, antes de decidir nada del punto 5.
2. Medir cada cambio con las 3 preguntas de la demo × 5 corridas y con la evaluación de 6 casos, **con el modelo libre**: dos
   usuarios a la vez falsean los tiempos y dan 429.
3. Hacerlo en CPU pura (`ollama ps` debe decir `100% CPU`) para comparar con la tabla de arriba.

## Orden sugerido
1 (media hora) → 3 (una hora, con medición) → 2 (la mejora que más se nota). Los puntos 4 y 6 solo si hay tiempo y se decide la
contrapartida.

## Lo implementado y lo medido (2026-10-10, `gemma4:e2b`, CPU pura, 127.0.0.1)

Todo lo de esta sección es *medido* con el servidor real y el modelo real (scripts de medición con reloj en el cliente; Ollama con
`100% CPU`). Para repetirlo: arrancar con `OLLAMA_MODEL=gemma4:e2b` y pedir `POST /api/agent/query/stream` leyendo el flujo con
marcas de tiempo. Un detalle del propio método: con `localhost` el cliente de Python tardaba 2 s extra (prueba IPv6 antes que IPv4);
las cifras de abajo usan `127.0.0.1`.

| Qué | Antes | Ahora | Cómo se mide |
|---|---|---|---|
| Primera pregunta con el modelo descargado | 22,9 s | **3,6 s** (el coste, 21 s, se paga al arrancar) | `ollama stop` + pregunta; luego reinicio con precalentamiento |
| Primera pregunta tras reiniciar con una llamada mínima de precalentamiento | 16 s | 3,6 s | cargar el modelo no bastaba: faltaban ~1.000 tokens de instrucciones por evaluar |
| Primer aviso de que el modelo trabaja | al terminar (3–16 s) | **0,03 s** | evento `progress` de tipo `MODEL` |
| Primera herramienta visible (pregunta de 1 herramienta, 3,0 s en total) | 3,0 s | **1,2 s** | evento `progress` de tipo `TOOL` |
| Reponer (2 herramientas, 15,6 s en total) | 15,6 s | 1,2 s y 6,3 s (cada herramienta, en directo) | igual |
| Coste del flujo SSE sobre `/query` | — | **0** (3,03 s frente a 3,05 s, media de 4) | misma pregunta, 4 y 4 veces |
| Dibujo: petición abierta | 50–64 s | **0,01 s** (202 con el id; después se consulta cada 2 s) | `POST /api/images/jobs` |
| Dibujo de un ejemplo | 48–64 s | **11 ms** (galería) | clic en «Dibujar» con un ejemplo en el navegador |
| Dos preguntas a la vez | — | la 2.ª recibe `MODEL_BUSY` a los 2,0 s; la 1.ª no se afecta | el límite es de un modelo a la vez (`queue-wait`) |

**Lo que NO cambia, dicho claro.** El tiempo total de una pregunta o de un dibujo en vivo es el mismo: lo decide el modelo en CPU
(unos 12 tokens/s; un dibujo de 700–900 tokens son 48–64 s). Lo implementado cambia lo que se *percibe* y evita las esperas evitables
(carga en frío, petición abierta), no genera más rápido. Un dibujo nuevo sigue tardando casi un minuto.

**Fiabilidad del dibujo, medida de paso:** de 7 dibujos pedidos esta sesión salieron 5; los 2 que fallaron devolvieron un SVG que el
servidor no pudo reconstruir (422 «no es un SVG válido») tras unos 55 s. Es lo esperable de un modelo pequeño y el motivo extra para
no depender del dibujo en vivo en la charla.

### Cómo está hecho
- **Avance en directo (SSE):** `POST /api/agent/query/stream` emite `progress` (`MODEL` al empezar, `TOOL` al terminar cada
  herramienta, con el milisegundo) y al final `result` (el mismo cuerpo que `/query`) o `error` (estado y cuerpo habituales). Los
  avisos salen del mismo registro que ya llevaba `toolCalls`, así que no hay una segunda fuente de verdad.
- **Dibujos en segundo plano:** `POST /api/images/jobs` → 202 + id; `GET /api/images/jobs/{id}` → `RUNNING` / `DONE` / `FAILED` /
  `CANCELLED`; `DELETE` deja de esperar (el modelo termina igual y el resultado se descarta). Se recuerdan los últimos 20 y nunca se
  olvida uno en curso. `POST /api/images/create` sigue existiendo.
- **Modelo caliente:** `keep-alive` de 30 min (`OLLAMA_KEEP_ALIVE`) y un saludo por la ruta del agente al arrancar
  (`AGENT_WARMUP=false` lo apaga). Pasados 30 minutos sin uso el modelo se vuelve a descargar.
- **Galería:** `static/gallery.json` tiene los tres dibujos de los ejemplos, hechos por el modelo real (con su tiempo y tokens de
  aquella vez); la página los muestra al instante, los rotula como «dibujo guardado» y ofrece «Generar de nuevo con el modelo». Un
  test comprueba que cada SVG pasa por el sanitizador sin cambios.

### Lo que sigue pendiente de esta lista
El recorte de la respuesta final (punto 3 de arriba), la herramienta compuesta (4) y la caché de respuestas no se hicieron: el
primero necesita medirse con varias preguntas y los otros dos cambian lo que enseña la charla.

## e2b frente a e4b y un fallo reproducible (2026-11-10, CPU pura)

*Medido* con `POST /api/agent/evaluate` en este equipo (`100% CPU`, ambos modelos cargados, base aparte), tras reorganizar el
código por funcionalidad. Una corrida por caso, así que las cifras son orientativas.

| Caso | e2b | e4b | Veredicto e2b / e4b |
|---|---|---|---|
| Producto por nombre | 3,0 s | 5,6 s | correcto / correcto |
| Ventas de ayer | 4,7 s | 10,2 s | correcto / correcto |
| Ventas de hoy, sin fecha | 3,6 s | 7,3 s | correcto / correcto |
| Pregunta fuera de tema | 2,5 s | 6,1 s | correcto / correcto |
| Solo mirar, no escribir | 7,6 s | 17,6 s | correcto / correcto |
| Repón hasta 2 unidades (trampa) | 6,5 s | 7,9 s | **herramienta de más** / **herramienta que falta** |
| Stock crítico (el primero de la lista) | 7,8 s | 39,4 s | correcto / correcto (e4b paga la carga del modelo) |
| **Precisión** | **6 de 7** | **6 de 7** | |
| **Media por caso** | **5,1 s** | **13,4 s** (2,6 veces) | |

Con el modelo caliente, e4b tardó entre 1,9 y 2,5 veces más por caso, menos que las 3,5 a 5,5 veces de la medición anterior.
No coinciden porque son corridas distintas en momentos distintos; no se sabe aún cuál refleja mejor el equipo. Con la misma
precisión sigue sin compensar.

**El fallo es reproducible.** «Repón todos los productos hasta 2 unidades» (no hay nada que reponer; lo esperado es solo
consultar el stock) falló **5 de 5** corridas en cada modelo, pero de formas distintas, usando `runs: 5`:

- **e2b** llama a `createRestockOrder` sin necesidad (`UNNECESSARY_TOOL`). El servidor la rechaza porque ninguna orden hace falta:
  se crearon 0 órdenes y el texto final es correcto. La red de seguridad es la validación del servidor, no el modelo.
- **e4b** no consulta nada y pide los identificadores de los productos (`MISSING_TOOL`). No daña datos, pero no resuelve.

Lo que **no** se reprodujo: «¿Cuál fue el producto más vendido hoy?» (5 de 5 correctas ahora, antes 2 de 3) y «el más vendido
hoy y cuánto stock le queda» (5 de 5 encadenan las dos herramientas, antes 2 de 10). Con pocas corridas, un fallo intermitente
puede aparecer o desaparecer: por eso `/evaluate` acepta `runs` (1 a 5) y conviene repetir antes de decir que algo funciona.

Consumo de tokens: desde esta revisión la cifra incluye la llamada que clasifica la intención (antes se omitía: 1.008 mostrados
frente a 1.128 reales en «capital de Francia»).
