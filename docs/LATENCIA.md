# Latencia: dónde se va el tiempo y qué hacer

Revisión por lectura de código y de las mediciones hechas durante el desarrollo. **No se ejecutó el modelo para este documento**:
lo que está medido se marca como *medido*; lo demás es *estimación* y dice cómo comprobarla.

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
Arquitectura: un puerto de salida de streaming y un adaptador SSE en `adapter/in/http`; el dominio no cambia. `AgentTracePort`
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
- **Un modelo más grande:** `gemma4:e4b` es de 3,5 a 5,5 veces más lento con la misma precisión medida (5 de 6).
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
