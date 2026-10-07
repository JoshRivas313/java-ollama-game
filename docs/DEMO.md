# Guía de la demostración

Pensada para una charla en vivo con el Wi-Fi apagado. Todo lo de esta guía está medido con `gemma4:e2b` en CPU.

## Antes de la charla (el día de la charla, no antes)

1. **Cierra la aplicación de la bandeja de Ollama** y arranca el servidor solo en CPU:
   ```bash
   CUDA_VISIBLE_DEVICES=-1 ollama serve
   ```
   Ollama se actualiza solo y reinicia su servidor con la GPU, que en este equipo se cuelga. Comprueba con `ollama ps`
   que el modelo no usa la GPU.
2. **Borra la base** (`localagent.db`) para que se vuelva a sembrar: las ventas de ejemplo son las de *hoy y ayer* y solo se
   crean con la base vacía. Con una base de días atrás, "¿producto más vendido hoy?" responde que no hay ventas.
3. Arranca el backend: `OLLAMA_MODEL=gemma4:e2b java -jar target/local-agent-0.1.0.jar`. Tras reiniciar el equipo puede
   tardar más de un minuto.
4. **Calienta el modelo** una o dos veces antes de empezar con cualquier pregunta: la primera consulta en frío tarda
   30–70 s, las siguientes 4–8 s.
5. Abre **http://localhost:8080** (nunca el `index.html` como archivo).
6. Ten abierto el video de respaldo en otra ventana.

## Qué enseñar en pantalla

- **Modo presentación** (botón "Presentación"): actívalo antes de empezar; recuerda la elección.
- **Línea de tiempo** bajo cada pregunta: señala que casi todo el tiempo es del modelo y que la herramienta es una marca
  de milisegundos. Es la respuesta a "¿por qué tarda?".
- **Barras de stock**: tras reponer, el tramo punteado muestra lo pendiente en la orden; el stock real no cambia.
- **Diapositivas** (`docs/diapositivas.html`, flechas para avanzar): el diagrama "todo en tu laptop" para abrir y la
  comparación `e2b` frente a `e4b` para justificar el modelo.

## Las tres preguntas, de más simple a más vistosa

| # | Pregunta | Qué enseña | Tiempo (caliente) |
|---|---|---|---|
| 1 | ¿Cuántas unidades quedan del Teclado Logitech? | El modelo elige `getProductByName` y responde con el dato real (3 unidades) | ~3,6 s |
| 2 | ¿Cuál fue el producto más vendido hoy? | Elige `getSalesSummary`: Mouse Logitech, 34 unidades | ~4–9 s |
| 3 | Revisa los productos críticos y repón todos hasta 20 unidades | Encadena `getLowStockProducts` y `createRestockOrder`; crea la orden #1 con 17, 18 y 16 unidades | ~7,6 s |

La tercera deja una orden real en la base: la interfaz marca las filas `■ EN ORDEN` y la orden con el sello `NUEVA`.

## El momento del Wi-Fi

1. Apaga el Wi-Fi **antes** de lanzar una pregunta, con la página ya cargada. El indicador de red pasa a un cable cortado
   y dice "sin internet · local".
2. Lanza la pregunta 1 o 3 y deja que el público vea que responde igual.
3. No recargues la página con el Wi-Fi apagado salvo que sea necesario: todo se sirve desde `localhost`, así que funciona,
   pero así evitas sorpresas del navegador.

## Si algo falla

| Síntoma | Causa probable | Qué hacer |
|---|---|---|
| El indicador dice "modelo no disponible" | Ollama apagado o reiniciado | Repite el paso 1 de la lista y espera unos segundos |
| La consulta no termina | Ollama usa la GPU y se colgó | Cierra Ollama, arráncalo con `CUDA_VISIBLE_DEVICES=-1` |
| "El modelo está ocupado" | Hay otra consulta en curso | Espera a que termine; solo atiende una a la vez |
| La pregunta 2 dice que no hay ventas | Base sembrada otro día | Borra `localagent.db` y reinicia el backend |
| La página dice "abierta como archivo" | Abriste `index.html` desde el disco | Abre http://localhost:8080 |

## Decir mientras espera

Mientras el modelo trabaja, la pantalla ya muestra un reloj y "decidiendo qué herramienta usar y consultando la base de
datos": es el momento de explicar que el modelo no inventa los datos, los pide a una herramienta, y que lo que aparece
en "Datos" es lo que devolvió la base, no lo que dijo el modelo.
