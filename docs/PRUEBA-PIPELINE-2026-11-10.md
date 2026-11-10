# Prueba del pipeline completo — 10 de noviembre de 2026

Recorrido de punta a punta con la aplicación real (`main`, JAR recién compilado), el modelo real `gemma4:e2b` en CPU pura
(`ollama ps`: `100% CPU`) y una base SQLite nueva y aparte. Un script llama a la API por HTTP con reloj en el cliente. Es **una
corrida**, en este equipo; no son percentiles ni una garantía.

## Antes del recorrido

| Comprobación | Resultado |
|---|---|
| `mvn clean package` | 313 pruebas Java, 0 fallos |
| `node --test src/test/js/app.test.mjs` | 105 pruebas de interfaz, 0 fallos |
| Precalentamiento del modelo al arrancar | 11,9 s |

## Recorrido (27 comprobaciones, 27 correctas)

| Etapa | Qué se comprobó | Resultado |
|---|---|---|
| Datos sin IA | estado del modelo, inventario (7), stock crítico (3), ventas de hoy, órdenes vacías, página estática | 10–80 ms cada una |
| Agente | stock del teclado → `getProductByName`, 3 unidades | 2,1 s |
| Agente | «más vendido hoy» → `getSalesSummary`, Mouse Logitech | 2,0 s; **5 de 5 repeticiones** |
| Agente | pregunta fuera de tema, sin herramientas | 1,7 s; 1.144 tokens (**incluye la clasificación**) |
| Agente | «repón los críticos hasta 20» → encadena `getLowStockProducts` y `createRestockOrder` | 11,2 s; orden #1 con 3 productos, guardada en SQLite |
| Agente | `thinking` activado | 25 s; devuelve el razonamiento |
| SSE | `progress` a los 13 ms y 1,2 s, `result` a los 2,2 s | correcto |
| Evaluación | `runs=2` con «repón hasta 2 unidades»; `runs=9` se rechaza con 400 | veredicto `UNNECESSARY_TOOL` ×2 |
| Boleta | la que cuadra: 3 líneas, sin avisos (8,8 s). La del delivery: avisa «suman 1200, dice 1215» (5,9 s) | correcto |
| Voz | un WAV de 16 kHz con voz sintética de Windows se transcribe exacto (0,7 s); un audio inválido da 422 | correcto |
| Quitar fondo | PNG RGBA del mismo tamaño, 81 % de los píxeles transparentes y el objeto central opaco (0,9–1,0 s) | correcto |
| Errores | modelo no permitido 422, mensaje vacío 400, producto inexistente 404 | correcto |
| Dibujo | trabajo en segundo plano: 202 en 14 ms, terminado en 27 s, SVG sin `script`, eventos ni recursos externos | correcto |

## Un fallo encontrado y corregido

En la primera corrida, «¿Cuál fue el producto más vendido hoy?» **falló**: el modelo no llamó a la herramienta y respondió que no
tenía acceso a la fecha, aunque el prompt la trae. Es el fallo intermitente ya conocido (en las mediciones anteriores salió 2 de 3,
luego 5 de 5, y ahora 0 de 1). No se arregló insistiendo con el prompt: **`getSalesSummary` ahora acepta la fecha como opcional y,
sin ella, usa la de hoy** (la pone el servidor). Con eso: 5 de 5 en la segunda corrida, con prueba unitaria nueva
(`SalesToolsTest`). Una corrida de 5 no demuestra que el fallo desapareció; repítelo con `POST /api/agent/evaluate` y `runs`.

## Lo que esta prueba no cubre

- **El Wi-Fi apagado.** No se desconectó la red; la aplicación solo habla con `localhost` y Ollama, pero la demostración real
  sigue pendiente de ensayo.
- **Navegador.** No se recorrió la página con clics; la interfaz se probó con sus 105 pruebas y comprobando que carga.
- **Concurrencia y carga:** una consulta a la vez, como en la charla.
- **GPU.** Solo CPU pura.
- **Micrófono real:** la voz fue sintética. **Fotos reales:** el recorte se probó con una imagen sintética.
