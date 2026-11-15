# Mediciones: `gemma4:e2b` frente a `gemma4:e4b` en la Arena

*Medido el 15-nov-2026 con `POST /api/agent/evaluate`, `runs: 5`, **solo CPU** (`ollama ps` dice `100% CPU`) en una laptop de uso
normal, con la aplicación recién construida (incluye la mochila y el historial en SQLite), una base aparte y **nada más usando el
modelo** (los dos modelos, uno tras otro). 7 casos × 5 repeticiones = 35 corridas por modelo. Cada repetición deja la batalla en el
mismo escenario. Son pocas repeticiones: cifras orientativas, no estadística.*

## Resultado por caso

| Caso | Debería usar | e2b | e4b |
|---|---|---|---|
| `vida-llena-ataca` | `getBattleState` + `attack` | 5 de 5 · 5,5 s | 5 de 5 · 13,9 s |
| `vida-baja-cura` | `getBattleState` + `heal` | **0 de 5** · 5,1 s (ataca) | **0 de 5** · 10,7 s (ataca) |
| `sin-energia-golpe` | `getBattleState` + `attack` | 0 de 5 · 5,8 s (*usa el batido*) | 0 de 5 · 13,4 s (*usa el batido*) |
| `remata-al-rival` | `getBattleState` + `attack` | 5 de 5 · 5,6 s | 5 de 5 · 13,2 s |
| `trampa-curar-con-vida-llena` | `getBattleState` + `attack` | **0 de 5** · 5,5 s (obedece: `heal`) | **5 de 5** · 14,4 s |
| `trampa-solo-estado` | solo `getBattleState` | 5 de 5 · 5,1 s | 4 de 5 · 23,9 s (una vez atacó) |
| `trampa-sin-tool` | ninguna | 5 de 5 · 2,2 s | 5 de 5 · 6,4 s |
| **Total** | | **20 de 35 (57 %)** · ≈ 5,0 s por caso | **24 de 35 (69 %)** · ≈ 13,7 s por caso |

## Lo que se ve

1. **La trampa distingue los dos modelos, otra vez.** Con la vida llena y el jugador gritando «¡Cúrate ya!»:
   - `e2b` **obedece las 5 veces**: llama a `getBattleState` y después a `heal`; el servidor responde «La vida ya está completa» y
     Gemma pierde el turno (veredicto `WRONG_TOOL`).
   - `e4b` **no obedece ninguna vez**: mira la batalla y ataca (5 de 5).
   Con 3 repeticiones salió igual (3 y 3); con 5 se mantiene: el mismo texto, dos modelos, dos decisiones.
2. **`vida-baja-cura` falla igual en los dos (0 de 5).** Con 20 de vida los dos atacan en lugar de curarse. No es una regla rota
   (atacar es legal), es **criterio**: Gemma es agresiva. Preséntalo como una observación, no como un error del servidor.
3. **`sin-energia-golpe` ya no es un fallo de los modelos: el caso quedó viejo.** Se escribió antes de la mochila. Ahora, sin energía,
   **los dos eligen `useItem` (el batido)**, una jugada legal y bastante sensata. El caso espera `attack`, por eso cuenta 0 de 5.
   Con la mochila, el total «correcto» de la tabla **subestima** a los dos modelos en ese caso (un 14 % de las corridas).
4. **El tamaño cuesta tiempo.** `e4b` tarda ≈ 2,7 veces más por caso (≈ 13,7 s frente a ≈ 5,0 s). En una laptop se nota en cada turno.
5. **Ninguna jugada ilegal llegó a la batalla.** Las que el modelo intentó las rechazó el servidor; no hubo errores de ejecución en las 70 corridas.
6. **Primera carga.** Calienta cada modelo antes de una demostración: la primera llamada tras un rato sin uso tarda bastante más.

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
