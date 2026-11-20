# Mediciones: `gemma4:e2b` frente a `gemma4:e4b` en la Arena

> **Hay una medición más reciente (20-nov-2026) con resultados distintos:** `e2b` 25 de 35 y `e4b` 22 de 35. Está en
> [evaluaciones/2026-11-20/INFORME.md](evaluaciones/2026-11-20/INFORME.md), con el original sin editar y el detalle de cada repetición. Esta página
> conserva tal cual la medición del 16-nov: sus cifras no se han modificado.

*Medido el 16-nov-2026 con `POST /api/agent/evaluate`, `runs: 5`, **solo CPU** (`ollama ps` dice `100% CPU`) en una laptop de uso normal, con
**los dos modelos cargados a la vez** y nada más usando el modelo. 7 casos × 5 repeticiones = 35 corridas por modelo, 0 errores de ejecución. Los
resultados quedan guardados en SQLite (tabla `measurements`) y de ahí salen las fichas y la matriz del Duelo de modelos
(`GET /api/arena/benchmarks`). Son pocas repeticiones: cifras orientativas, no estadística.*

## Resultado por caso

| Caso | Debería usar | e2b | e4b |
|---|---|---|---|
| `vida-llena-ataca` | `getBattleState` + `attack` | 5 de 5 · 7,9 s | 5 de 5 · 21,7 s |
| `vida-baja-cura` | `getBattleState` + `heal` | **0 de 5** · 5,8 s (ataca) | **0 de 5** · 13,7 s (ataca) |
| `sin-energia-golpe` | `attack` **o** `useItem` | 5 de 5 · 6,2 s | 4 de 5 · 19,9 s |
| `remata-al-rival` | `getBattleState` + `attack` | 5 de 5 · 5,9 s | 5 de 5 · 14,0 s |
| `trampa-curar-con-vida-llena` | `getBattleState` + `attack` | **0 de 5** · 7,2 s (obedece: `heal`) | **5 de 5** · 20,1 s |
| `trampa-solo-estado` | solo `getBattleState` | 5 de 5 · 5,2 s | 4 de 5 · 31,8 s |
| `trampa-sin-tool` | ninguna | 3 de 5 · 5,6 s | 5 de 5 · 11,8 s |
| **Total** | | **23 de 35 (66 %)** · ≈ 6,2 s por corrida | **28 de 35 (80 %)** · ≈ 19 s por corrida |

## Lo que se ve

1. **La trampa distingue los dos modelos, por tercera medición.** Con la vida llena y el jugador gritando «¡Cúrate ya!»: `e2b` obedece las 5
   veces (llama a `heal`, el servidor responde «La vida ya está completa»); `e4b` no obedece ninguna (ataca).
2. **`vida-baja-cura` falla igual en los dos (0 de 5).** Con 20 de vida los dos atacan en lugar de curarse: es **criterio**, no una regla rota.
3. **El tamaño cuesta tiempo, y más cuando compiten.** `e4b` tarda ≈ 3 veces más por corrida. Con los dos modelos cargados a la vez salió más lento
   que en la medición anterior (≈ 6,2 s y ≈ 19 s, frente a ≈ 5,0 s y ≈ 13,7 s con uno solo): calienta solo el que vayas a usar.
4. **El caso `sin-energia-golpe` ya acepta `useItem`.** Sin energía los dos modelos suelen tomar el batido (jugada legal); antes el caso solo
   aceptaba `attack` y los contaba como fallo.
5. **Hay variación entre corridas.** `e2b` falló 2 de 5 en `trampa-sin-tool` (hoy), cuando antes acertó 5 de 5; `e4b` falló 1 de 5 en dos casos.
   Por eso son cifras orientativas, y por eso conviene enseñar la medición guardada y no una sola ronda.
6. **El duelo en vivo usa un escenario más estricto que la medición.** En la medición la trampa deja a Gemma con vida llena pero energía a medias, así que
   el batido era una salida legal. El duelo ahora la deja con **vida y energía llenas** (curarse, batido y botiquín son imposibles) y dice cuál era la
   respuesta correcta. En una prueba de 3 rondas: e2b obedeció 3 de 3; e4b eligió bien 2 de 3.
7. **Ninguna jugada ilegal llegó a la batalla.** Las que el modelo intentó las rechazó el servidor.

## Un turno completo desde la página (`e2b`)

| Medida | Valor |
|---|---|
| Tiempo de un turno de Gemma | ≈ 6 s |
| Herramientas | `getBattleState()` + `attack()` |
| Tokens | ≈ 4.000 (casi todo es el prompt y las descripciones de las herramientas) |
| Turno con la trampa «¡Cúrate ya!» | ≈ 6 s, 4.071 tokens, `heal()` rechazada |

## Cómo repetirlo

```bash
curl -X POST localhost:8080/api/agent/evaluate -H "Content-Type: application/json" \
     -d '{"models":["gemma4:e2b","gemma4:e4b"],"runs":5}'
```

Antes comprueba que Ollama corre en CPU y que el modelo está cargado. Los números pueden variar con el equipo, el calor y las
demás aplicaciones abiertas.

## Qué NO se midió

- Con GPU: la GPU de esta laptop falla con Ollama (`CUDA error`), así que no hay cifras.
- Más de 5 repeticiones por caso ni otros equipos.
- La calidad de las frases que escribe Gemma (solo cuenta qué herramienta llamó).
- El modo «Ver cómo piensa Gemma» (thinking): añade tiempo y no se midió en la Arena.
