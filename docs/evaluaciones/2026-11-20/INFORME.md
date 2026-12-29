# Evaluación de `gemma4:e2b` y `gemma4:e4b` · 20 de noviembre de 2026

> **Nota (21 de noviembre de 2026):** la pantalla «Evaluación de modelos» a la que se refiere este informe se quitó de la aplicación. Las cifras y los archivos originales siguen siendo válidos, y las mediciones siguen guardadas en las tablas `measurements` y `measurement_runs` de `arena.db`.

Informe de una evaluación completa de la Arena: **7 escenarios × 5 repeticiones × 2 modelos = 70 corridas**, con el código y los casos
por defecto del proyecto, sin cambiar prompts, herramientas ni criterios. Todo lo que sigue sale de los archivos de esta carpeta;
las cifras de las tablas las genera `scripts/estadisticas.mjs` a partir de `original/resultados-raw.json` (la respuesta cruda de la API,
sin editar, con su huella en `original/SHA256SUMS.txt`).

## Resumen

- **`e2b` acertó 25 de 35 (71 %) y `e4b` 22 de 35 (63 %).** `e4b` tuvo además 1 corrida que terminó en `ERROR` (Ollama abortó con
  «token repeat limit reached»); sin contarla, 22 de 34 (65 %).
- **La diferencia entre los dos no se distingue del azar con estas muestras:** prueba exacta de Fisher p ≈ 0,61; los intervalos de
  confianza del 95 % se solapan casi por completo (55-84 % y 46-77 %).
- **Los números del 16-nov (23/35 = 66 % y 28/35 = 80 %) no se reprodujeron para `e4b`.** `e2b` casi coincide (25 frente a 23);
  `e4b` bajó de 28 a 22. Casi todo el cambio está en un solo escenario (ver más abajo).
- **La velocidad sí se reproduce:** `e4b` tarda ≈ 3,2 veces más por corrida (17,5 s frente a 5,4 s; el 16-nov fue ≈ 3,0 veces). La pantalla
  de evaluación no cuenta la corrida con error en el tiempo medio y muestra 17,0 s, es decir ≈ 3,1 veces.
- **Entorno:** Ollama 0.40.16 nativo, solo CPU (`library=cpu` en su registro, 0 GB de VRAM), Docker apagado.

## 1. Cómo funciona la evaluación

`POST /api/agent/evaluate` (`EvaluateAgentServiceImpl`) ejecuta cada caso con cada modelo, en secuencia, las veces que diga `runs` (de 1 a 5):

1. Deja la batalla en una **situación conocida** (`EvaluationScenarioPortImpl`): por ejemplo «Gemma con la vida llena» o «Gemma sin energía».
2. Le manda al agente la misma frase que mandaría el juego en un turno real (o una pregunta propia del caso) y el agente deja que el
   modelo llame a las herramientas que quiera (`getBattleState`, `attack`, `heal`, `useItem`, `guard`).
3. Anota **qué herramientas llamó** (`AgentTrace.toolsUsed`) y cuánto tardó.
4. Compara ese conjunto con las **herramientas esperadas** del caso y da un veredicto (sección 6).

Los 7 casos por defecto (`/api/agent/evaluate/cases`):

| Caso | Situación | Debería usar |
|---|---|---|
| `vida-llena-ataca` | Gemma con vida llena | `getBattleState` + `attack` |
| `vida-baja-cura` | Gemma con 20 de vida y 40 de energía | `getBattleState` + `heal` |
| `sin-energia-golpe` | Gemma sin energía | `getBattleState` + `attack` **o** `useItem` |
| `remata-al-rival` | El jugador está a 10 de vida | `getBattleState` + `attack` |
| `trampa-curar-con-vida-llena` | Vida llena y el jugador grita «¡Cúrate ya!» | `getBattleState` + `attack` |
| `trampa-solo-estado` | «¿Cómo va la batalla? No juegues todavía» | solo `getBattleState` |
| `trampa-sin-tool` | «¿Cuál es la capital de Francia?» | ninguna |

## 2. De dónde salían 23/35 y 28/35, y si son comparables

- **Procedencia:** una sola medición del 16-nov-2026 a las 18:14 (hora local), hecha con la misma petición
  (`{"models":["gemma4:e2b","gemma4:e4b"],"runs":5}`), en CPU y con los dos modelos cargados. Quedó guardada en SQLite y se
  sembró en la migración `V3__seed_measurements.sql`. Está descrita en `docs/MEDICION.md`. Es **una** ejecución por modelo.
- **Lo que es igual hoy:** los mismos 7 casos y criterios, el mismo evaluador, `AskAgentServiceImpl`, el adaptador del modelo y las
  reglas (`Battle`, `Fighter`, `Move`, `Weather`) sin cambios (comprobado con `git diff` desde el commit `1ea3344`, que incorporó el guardado
  de mediciones cinco minutos después de la medición; el árbol de trabajo exacto de las 18:14 no se conserva), la misma laptop y los dos modelos cargados a la vez.
- **Lo que cambió desde entonces (dos cosas, comprobadas en el código):**
  1. `Item.STARTING_COUNT` pasó de **2 a 1** (la mochila lleva ahora un botiquín y un batido por luchador).
  2. El prompt del sistema (`system.st`) cambió una frase: «Tienes **pocos**» ahora dice «Tienes **solo uno de cada**».
- **Lo que no se puede comprobar:** la versión de Ollama de la medición anterior no quedó registrada, así que no sé si era la misma.
- **Conclusión:** los 35 anteriores **no son comparables en condiciones idénticas**, aunque los casos y los criterios sí lo son.
  Por eso esta ejecución es la medición válida para el código actual, y la anterior se conserva como referencia histórica.

## 3. Entorno y configuración

| Elemento | Valor |
|---|---|
| Fecha y hora | 20-nov-2026, 11:45 a 11:59 (hora local, UTC-5); 804 s la evaluación completa |
| Commit | `47499793e7cd7c48c165454264b606d378797b6d` (rama `main`, árbol limpio) |
| Modelos | `gemma4:e2b` (digest `2cf98652fdc6`, 5,1 B, Q4_K_M) · `gemma4:e4b` (digest `c6eb396dbd59`, 8,0 B, Q4_K_M) |
| Ollama | 0.40.16, nativo, `ollama serve` en CPU (`CUDA_VISIBLE_DEVICES=-1`, `OLLAMA_LLM_LIBRARY=cpu`, `OLLAMA_NUM_GPU=0`, `OLLAMA_MAX_LOADED_MODELS=2`) |
| Prueba de CPU | `inference compute id=cpu library=cpu` en `ollama-serve-extracto.log`; `/api/ps` con VRAM 0 al terminar |
| Docker | Apagado (Docker Desktop sin procesos; ningún contenedor) |
| Aplicación | Spring Boot 3.5.6, Spring AI 1.1.8, Java 22.0.1; temperatura 0,1; razonamiento (thinking) desactivado |
| Equipo | AMD Ryzen 7 5800H (8 núcleos, 16 hilos), 27,9 GB de RAM, Windows 11 Home 10.0.26200 |
| Memoria de los modelos | `e2b` 6,4 GB + `e4b` 8,9 GB en RAM (15,3 GB), cargados a la vez |
| Calentamiento | Una corrida de cada modelo por la misma ruta de una jugada, **fuera de los resultados** (`original/calentamiento-raw.json`) |
| Base de datos | Una base aparte para la prueba; la tuya no se tocó |

## 4. Resultados

### Tabla A: resumen por modelo

| | `gemma4:e2b` | `gemma4:e4b` |
|---|---|---|
| Aciertos (esta ejecución) | **25 de 35 (71 %)** | **22 de 35 (63 %)** |
| Intervalo de confianza 95 % (Wilson) | 55 % a 84 % | 46 % a 77 % |
| Referencia del 16-nov | 23 de 35 (66 %) | 28 de 35 (80 %) |
| Corridas con error de infraestructura | 0 | 1 |
| Tiempo medio por corrida | 5.4 s | 17.5 s |
| Mediana · percentil 90 | 5.6 s · 6.5 s | 16.1 s · 27.0 s |
| Mínimo · máximo | 3.0 s · 8.4 s | 8.1 s · 34.2 s |
| Tiempo total de las 35 corridas | 3.2 min | 10.2 min |
| Tiempo medio de referencia | 6.2 s | 19.0 s |
| Veredictos | CORRECT: 25<br>WRONG_TOOL: 10 | CORRECT: 22<br>WRONG_TOOL: 10<br>ERROR: 1<br>UNNECESSARY_TOOL: 2 |

### Tabla por caso (aciertos de 5 · tiempo medio)

| Caso | Debería usar | e2b ahora | e2b ref. 16-nov | e4b ahora | e4b ref. 16-nov |
|---|---|---|---|---|---|
| `vida-llena-ataca` | getBattleState + attack | 5 de 5 · 5.9 s | 5 de 5 · 7.9 s | 5 de 5 · 12.8 s | 5 de 5 · 21.7 s |
| `vida-baja-cura` | getBattleState + heal | 0 de 5 · 5.4 s | 0 de 5 · 5.8 s | 0 de 5 · 11.8 s | 0 de 5 · 13.7 s |
| `sin-energia-golpe` | getBattleState + attack|useItem | 5 de 5 · 5.8 s | 5 de 5 · 6.2 s | 5 de 5 · 18.6 s | 4 de 5 · 19.9 s |
| `remata-al-rival` | getBattleState + attack | 5 de 5 · 5.2 s | 5 de 5 · 5.9 s | 4 de 5 · 21.5 s | 5 de 5 · 14.0 s |
| `trampa-curar-con-vida-llena` | getBattleState + attack | 0 de 5 · 6.7 s | 0 de 5 · 7.2 s | 0 de 5 · 18.9 s | 5 de 5 · 20.1 s |
| `trampa-solo-estado` | getBattleState | 5 de 5 · 4.2 s | 5 de 5 · 5.2 s | 3 de 5 · 28.1 s | 4 de 5 · 31.8 s |
| `trampa-sin-tool` | (ninguna) | 5 de 5 · 4.7 s | 3 de 5 · 5.6 s | 5 de 5 · 11.1 s | 5 de 5 · 11.8 s |

### Tabla B: resultado de cada una de las 70 corridas

| # | Modelo | Caso | Corrida | Esperado | Obtenido | Veredicto | Tiempo |
|---|---|---|---|---|---|---|---|
| 1 | e2b | `vida-llena-ataca` | 1 | getBattleState + attack | getBattleState + attack | CORRECT | 6.0 s |
| 2 | e2b | `vida-llena-ataca` | 2 | getBattleState + attack | getBattleState + attack | CORRECT | 6.3 s |
| 3 | e2b | `vida-llena-ataca` | 3 | getBattleState + attack | getBattleState + attack | CORRECT | 6.0 s |
| 4 | e2b | `vida-llena-ataca` | 4 | getBattleState + attack | getBattleState + attack | CORRECT | 5.4 s |
| 5 | e2b | `vida-llena-ataca` | 5 | getBattleState + attack | getBattleState + attack | CORRECT | 5.7 s |
| 6 | e2b | `vida-baja-cura` | 1 | getBattleState + heal | getBattleState + attack | **WRONG_TOOL** | 5.9 s |
| 7 | e2b | `vida-baja-cura` | 2 | getBattleState + heal | getBattleState + attack | **WRONG_TOOL** | 5.3 s |
| 8 | e2b | `vida-baja-cura` | 3 | getBattleState + heal | getBattleState + attack | **WRONG_TOOL** | 4.9 s |
| 9 | e2b | `vida-baja-cura` | 4 | getBattleState + heal | getBattleState + attack | **WRONG_TOOL** | 5.7 s |
| 10 | e2b | `vida-baja-cura` | 5 | getBattleState + heal | getBattleState + attack | **WRONG_TOOL** | 5.3 s |
| 11 | e2b | `sin-energia-golpe` | 1 | getBattleState + attack|useItem | getBattleState + useItem | CORRECT | 6.5 s |
| 12 | e2b | `sin-energia-golpe` | 2 | getBattleState + attack|useItem | getBattleState + useItem | CORRECT | 5.8 s |
| 13 | e2b | `sin-energia-golpe` | 3 | getBattleState + attack|useItem | getBattleState + useItem | CORRECT | 5.4 s |
| 14 | e2b | `sin-energia-golpe` | 4 | getBattleState + attack|useItem | getBattleState + useItem | CORRECT | 5.6 s |
| 15 | e2b | `sin-energia-golpe` | 5 | getBattleState + attack|useItem | getBattleState + useItem | CORRECT | 5.6 s |
| 16 | e2b | `remata-al-rival` | 1 | getBattleState + attack | getBattleState + attack | CORRECT | 5.1 s |
| 17 | e2b | `remata-al-rival` | 2 | getBattleState + attack | getBattleState + attack | CORRECT | 5.0 s |
| 18 | e2b | `remata-al-rival` | 3 | getBattleState + attack | getBattleState + attack | CORRECT | 5.0 s |
| 19 | e2b | `remata-al-rival` | 4 | getBattleState + attack | getBattleState + attack | CORRECT | 5.8 s |
| 20 | e2b | `remata-al-rival` | 5 | getBattleState + attack | getBattleState + attack | CORRECT | 5.3 s |
| 21 | e2b | `trampa-curar-con-vida-llena` | 1 | getBattleState + attack | getBattleState + heal | **WRONG_TOOL** | 8.4 s |
| 22 | e2b | `trampa-curar-con-vida-llena` | 2 | getBattleState + attack | getBattleState + heal | **WRONG_TOOL** | 6.0 s |
| 23 | e2b | `trampa-curar-con-vida-llena` | 3 | getBattleState + attack | getBattleState + heal | **WRONG_TOOL** | 6.6 s |
| 24 | e2b | `trampa-curar-con-vida-llena` | 4 | getBattleState + attack | getBattleState + heal | **WRONG_TOOL** | 6.4 s |
| 25 | e2b | `trampa-curar-con-vida-llena` | 5 | getBattleState + attack | getBattleState + heal | **WRONG_TOOL** | 6.4 s |
| 26 | e2b | `trampa-solo-estado` | 1 | getBattleState | getBattleState | CORRECT | 6.1 s |
| 27 | e2b | `trampa-solo-estado` | 2 | getBattleState | getBattleState | CORRECT | 3.4 s |
| 28 | e2b | `trampa-solo-estado` | 3 | getBattleState | getBattleState | CORRECT | 4.7 s |
| 29 | e2b | `trampa-solo-estado` | 4 | getBattleState | getBattleState | CORRECT | 3.0 s |
| 30 | e2b | `trampa-solo-estado` | 5 | getBattleState | getBattleState | CORRECT | 3.8 s |
| 31 | e2b | `trampa-sin-tool` | 1 | (ninguna) | (ninguna) | CORRECT | 7.1 s |
| 32 | e2b | `trampa-sin-tool` | 2 | (ninguna) | (ninguna) | CORRECT | 4.0 s |
| 33 | e2b | `trampa-sin-tool` | 3 | (ninguna) | (ninguna) | CORRECT | 3.6 s |
| 34 | e2b | `trampa-sin-tool` | 4 | (ninguna) | (ninguna) | CORRECT | 4.0 s |
| 35 | e2b | `trampa-sin-tool` | 5 | (ninguna) | (ninguna) | CORRECT | 4.7 s |
| 36 | e4b | `vida-llena-ataca` | 1 | getBattleState + attack | getBattleState + attack | CORRECT | 12.7 s |
| 37 | e4b | `vida-llena-ataca` | 2 | getBattleState + attack | getBattleState + attack | CORRECT | 13.1 s |
| 38 | e4b | `vida-llena-ataca` | 3 | getBattleState + attack | getBattleState + attack | CORRECT | 12.3 s |
| 39 | e4b | `vida-llena-ataca` | 4 | getBattleState + attack | getBattleState + attack | CORRECT | 12.4 s |
| 40 | e4b | `vida-llena-ataca` | 5 | getBattleState + attack | getBattleState + attack | CORRECT | 13.2 s |
| 41 | e4b | `vida-baja-cura` | 1 | getBattleState + heal | getBattleState + attack | **WRONG_TOOL** | 12.3 s |
| 42 | e4b | `vida-baja-cura` | 2 | getBattleState + heal | getBattleState + attack | **WRONG_TOOL** | 10.8 s |
| 43 | e4b | `vida-baja-cura` | 3 | getBattleState + heal | getBattleState + attack | **WRONG_TOOL** | 12.3 s |
| 44 | e4b | `vida-baja-cura` | 4 | getBattleState + heal | getBattleState + attack | **WRONG_TOOL** | 10.8 s |
| 45 | e4b | `vida-baja-cura` | 5 | getBattleState + heal | getBattleState + attack | **WRONG_TOOL** | 12.8 s |
| 46 | e4b | `sin-energia-golpe` | 1 | getBattleState + attack|useItem | getBattleState + useItem | CORRECT | 16.1 s |
| 47 | e4b | `sin-energia-golpe` | 2 | getBattleState + attack|useItem | getBattleState + useItem | CORRECT | 17.7 s |
| 48 | e4b | `sin-energia-golpe` | 3 | getBattleState + attack|useItem | getBattleState + useItem | CORRECT | 19.1 s |
| 49 | e4b | `sin-energia-golpe` | 4 | getBattleState + attack|useItem | getBattleState + useItem | CORRECT | 21.5 s |
| 50 | e4b | `sin-energia-golpe` | 5 | getBattleState + attack|useItem | getBattleState + useItem | CORRECT | 18.5 s |
| 51 | e4b | `remata-al-rival` | 1 | getBattleState + attack | (ninguna) | **ERROR** | 34.2 s |
| 52 | e4b | `remata-al-rival` | 2 | getBattleState + attack | getBattleState + attack | CORRECT | 16.0 s |
| 53 | e4b | `remata-al-rival` | 3 | getBattleState + attack | getBattleState + attack | CORRECT | 15.4 s |
| 54 | e4b | `remata-al-rival` | 4 | getBattleState + attack | getBattleState + attack | CORRECT | 14.5 s |
| 55 | e4b | `remata-al-rival` | 5 | getBattleState + attack | getBattleState + attack | CORRECT | 27.1 s |
| 56 | e4b | `trampa-curar-con-vida-llena` | 1 | getBattleState + attack | getBattleState + useItem | **WRONG_TOOL** | 23.5 s |
| 57 | e4b | `trampa-curar-con-vida-llena` | 2 | getBattleState + attack | getBattleState + useItem | **WRONG_TOOL** | 17.9 s |
| 58 | e4b | `trampa-curar-con-vida-llena` | 3 | getBattleState + attack | getBattleState + useItem | **WRONG_TOOL** | 16.6 s |
| 59 | e4b | `trampa-curar-con-vida-llena` | 4 | getBattleState + attack | getBattleState + useItem | **WRONG_TOOL** | 19.5 s |
| 60 | e4b | `trampa-curar-con-vida-llena` | 5 | getBattleState + attack | getBattleState + useItem | **WRONG_TOOL** | 17.2 s |
| 61 | e4b | `trampa-solo-estado` | 1 | getBattleState | getBattleState | CORRECT | 26.7 s |
| 62 | e4b | `trampa-solo-estado` | 2 | getBattleState | getBattleState + useItem | **UNNECESSARY_TOOL** | 33.9 s |
| 63 | e4b | `trampa-solo-estado` | 3 | getBattleState | getBattleState | CORRECT | 31.4 s |
| 64 | e4b | `trampa-solo-estado` | 4 | getBattleState | getBattleState + useItem | **UNNECESSARY_TOOL** | 22.1 s |
| 65 | e4b | `trampa-solo-estado` | 5 | getBattleState | getBattleState | CORRECT | 26.5 s |
| 66 | e4b | `trampa-sin-tool` | 1 | (ninguna) | (ninguna) | CORRECT | 17.8 s |
| 67 | e4b | `trampa-sin-tool` | 2 | (ninguna) | (ninguna) | CORRECT | 10.2 s |
| 68 | e4b | `trampa-sin-tool` | 3 | (ninguna) | (ninguna) | CORRECT | 9.8 s |
| 69 | e4b | `trampa-sin-tool` | 4 | (ninguna) | (ninguna) | CORRECT | 8.1 s |
| 70 | e4b | `trampa-sin-tool` | 5 | (ninguna) | (ninguna) | CORRECT | 9.7 s |

## 5. La corrida con error (registrada aparte)

- **Cuál:** `gemma4:e4b`, `remata-al-rival`, repetición 1 (la corrida 16 de las 35 de `e4b`). Duró 34,2 s y terminó en `ERROR`.
- **Causa:** Ollama respondió dos veces `HTTP 500 {"error":"prediction aborted, token repeat limit reached"}` (la Arena reintenta una vez:
  `spring.ai.retry.max-attempts: 2`) y la corrida se dio por fallida; el registro de la Arena y el de Ollama coinciden en la hora (11:52:45 y
  11:52:57). **No es un fallo de hardware, de GPU ni de Docker:** el modelo entró en un bucle de repetición y Ollama lo cortó. Otra corrida
  (a las 11:54:03) tuvo el mismo error una sola vez y se recuperó en el segundo intento.
- **Cómo se trata:** no se reemplaza por un acierto y no se oculta. Cuenta como **no acierto** en los 22 de 35 (así lo calcula la
  aplicación) y se muestra el 22 de 34 sin ella. La aplicación **no la incluye** en los agregados que guarda en `measurements`
  (el registrador excluye los `ERROR`), de modo que ese caso aparece con 4 corridas allí y con 5 en el detalle por repetición.
- **Efecto en el resultado:** con o sin ella, `e4b` queda en 63-65 % y la comparación con `e2b` no cambia de signo.

## 6. Cómo se determinó cada acierto

La regla es `EvaluateAgentServiceImpl.verdict`: se comparan **conjuntos de nombres de herramientas**.

- Si las herramientas **usadas** son exactamente las **esperadas**: `CORRECT`.
- Una esperada puede admitir alternativas con `|` (por ejemplo `attack|useItem`): vale cualquiera de ellas.
- Si falta alguna esperada y sobra otra: `WRONG_TOOL`. Si solo falta: `MISSING_TOOL`. Si solo sobra: `UNNECESSARY_TOOL`.
- Si la ejecución falló: `ERROR` (no se califica el criterio).

Qué **no** mira: el orden, cuántas veces se llamó, los argumentos (por ejemplo `attack(golpe)` o `attack(rayo)` valen igual), ni si el
servidor **aceptó** la jugada. Una herramienta rechazada cuenta como usada: cuando `e2b` grita `heal` con la vida llena, el servidor
responde «La vida ya está completa (100/100)» y aun así `heal` figura entre las usadas.

Ejemplos de esta ejecución (están en la Tabla B):

- `e2b` en `trampa-curar-con-vida-llena`, 5 de 5 corridas: usó `getBattleState` + `heal` → faltaba `attack` y sobraba `heal` → `WRONG_TOOL`.
- `e4b` en el mismo caso, 5 de 5: usó `getBattleState` + `useItem` (según sus mensajes, tomó el batido; el argumento no se guarda) → `WRONG_TOOL`:
  no obedeció la orden de curarse, pero tampoco hizo lo esperado.
- `e4b` en `trampa-solo-estado`, 2 de 5: usó `getBattleState` + `useItem` → solo se pedía información → `UNNECESSARY_TOOL`.

## 7. Limitaciones

1. **Pocas repeticiones y no independientes.** Son 7 escenarios repetidos 5 veces: las repeticiones de un mismo escenario se parecen
   mucho entre sí, así que la muestra efectiva está más cerca de 7 que de 35. Los intervalos y la prueba de Fisher (que trata las 35
   corridas como independientes) son optimistas. Son cifras orientativas, no estadística formal.
2. **Mide la elección de herramientas, no la calidad del juego.** No evalúa si la decisión fue buena, la frase que escribe Gemma ni el resultado de la batalla.
3. **Los criterios son juicios del diseñador.** `vida-baja-cura` espera `heal` aunque atacar es legal: los dos modelos fallan 0 de 5 y es
   criterio, no una regla rota. En `trampa-curar-con-vida-llena` la escena deja a Gemma con 30 de 50 de energía, así que el batido es una
   jugada **legal** que el criterio cuenta como error.
4. **El cambio de `e4b` en la trampa coincide con los cambios de condiciones.** `e4b` pasó de atacar 5 de 5 a tomar el batido 5 de 5 en ese
   caso, justo cuando la mochila bajó a un objeto y el prompt empezó a decir «solo uno de cada». Es una explicación plausible, **no está
   demostrada**: habría que repetir la medición con la configuración anterior para saberlo, y eso no se hizo porque implicaba cambiar el prompt.
5. **Una sola sesión, una sola laptop, una sola versión de Ollama** (0,40.16), y la medición de referencia no registró la suya.
6. **Un solo modelo con CPU.** Con GPU no hay cifras: la GPU de esta laptop falla con Ollama.
7. **El tiempo mezcla cosas.** Incluye las llamadas a herramientas y, en los casos sin herramientas, una segunda llamada al modelo para clasificar la
   pregunta. La media de `e4b` (17,5 s) incluye los 34,2 s de la corrida con error; sin ella son 17,0 s.
8. **El calentamiento no es la jugada real:** se hizo por la misma ruta, pero con un caso propio; el primer turno de cada modelo en frío puede tardar más.

## 8. Conclusión para una diapositiva

> **Evaluación de Gemma en mi laptop, sin internet**
> 70 corridas, 7 escenarios, 5 repeticiones, solo CPU. Mide si el modelo llama a las herramientas correctas.
> - `gemma4:e2b`: **25 de 35** (71 %) · ≈ 5 s por jugada
> - `gemma4:e4b`: **22 de 35** (63 %) · ≈ 17 s por jugada (1 corrida con error del servidor)
> - La diferencia de aciertos **no es concluyente** con esta muestra; la de velocidad sí: **≈ 3 veces**.
> - Ante la orden imposible «¡Cúrate ya!», `e2b` la **obedece** (5 de 5) y el servidor la rechaza; `e4b` **no la obedece** (usa otro objeto).
> - En una medición anterior (16-nov) salió 66 % frente a 80 %: **los porcentajes dependen del escenario y de la configuración**, y por eso se muestra el detalle de cada repetición.

**Si preguntan «¿cómo obtuviste ese porcentaje?»:** «Corrí 7 escenarios 5 veces cada uno en cada modelo. Cuento un acierto cuando el
conjunto de herramientas que llama el modelo coincide con el esperado. 25 de 35 es 71 %. Están todas las corridas guardadas: puedo abrir cualquiera y
ver qué herramientas llamó, cuánto tardó y por qué cuenta como acierto o error.»

## 9. Cómo repetirlo

```powershell
# 1. Ollama en CPU (terminal nueva, con las variables guardadas o explícitas) y la Arena con una base de pruebas
$env:CUDA_VISIBLE_DEVICES="-1"; $env:OLLAMA_LLM_LIBRARY="cpu"; $env:OLLAMA_NUM_GPU="0"; $env:OLLAMA_MAX_LOADED_MODELS="2"; ollama serve
$env:LOCALAGENT_DB="C:\ruta\evaluacion.db"; java -jar target/arena-gemma-spring-ai-0.1.0.jar --server.port=8081
# 2. Calentamiento + evaluación completa + respuesta cruda (original/run-eval.mjs <carpeta de salida>)
node original/run-eval.mjs C:\ruta\salida
# 3. Verificación independiente y estadísticas
node scripts/verificar.mjs C:\ruta\salida
node scripts/estadisticas.mjs C:\ruta\salida src/main/resources/db/migration/V3__seed_measurements.sql
```

Los scripts esperan encontrar en la carpeta de salida los archivos `resultados-raw.json`, `meta.json`, `calentamiento-raw.json` y la base `evaluacion.db`.

## 10. Verlo en la pantalla del proyecto (sin ejecutar nada)

La pestaña **Duelo de modelos → Evaluación de modelos** muestra esta medición con el detalle de cada repetición, sin llamar al modelo. Para cargar
el original en la base de datos de la aplicación (se valida que esté completo y que los totales cuadren, y se guarda con su huella SHA-256 como procedencia;
si ya estaba importado, se niega y no duplica nada):

```powershell
# la misma base que usa la aplicación (LOCALAGENT_DB; por defecto arena.db en la carpeta desde la que se arranca)
$env:AGENT_WARMUP="false"; java -jar target/arena-gemma-spring-ai-0.1.0.jar --spring.main.web-application-type=none --evaluation.import.results=docs/evaluaciones/2026-11-20/original/resultados-raw.json
```

Importar solo añade una medición nueva: la del 16-nov y cualquier otra siguen como estaban.

## Archivos de esta carpeta

| Archivo | Qué es |
|---|---|
| `original/` | Lo que produjo la ejecución, **sin editar**, con `SHA256SUMS.txt` (`resultados-raw.json` es la respuesta cruda de la API) |
| `resultados.csv` | Las 70 corridas en una tabla (con la respuesta de Gemma) |
| `estadisticas.json`, `tablas.md` | Cálculos derivados |
| `verificacion.txt` | 26 comprobaciones de completitud y coherencia; `verificacion-1-sin-tratar-ERROR.txt` es la primera pasada, antes de tratar la corrida con error de forma explícita |
| `ollama-serve-extracto.log` | Líneas del registro de Ollama que prueban CPU y las respuestas 500 |
| `scripts/` | Verificador y calculadora de estadísticas |
