# Mediciones: `gemma4:e2b` frente a `gemma4:e4b` en la Arena

*Medido con `POST /api/agent/evaluate`, `runs: 3`, **solo CPU** (`ollama ps` dice `100% CPU`) en una laptop de uso normal, con
la aplicación recién construida y una base aparte. Son 7 casos × 3 repeticiones = 21 corridas por modelo. Cada repetición deja
la batalla en el mismo escenario. Son pocas repeticiones: cifras orientativas, no estadística.*

## Resultado por caso

| Caso | Debería usar | e2b | e4b |
|---|---|---|---|
| `vida-llena-ataca` | `getBattleState` + `attack` | 3 de 3 · 4,7 s | 3 de 3 · 20,4 s (*incluye cargar el modelo*) |
| `vida-baja-cura` | `getBattleState` + `heal` | **0 de 3** · 4,8 s | **0 de 3** · 11,2 s |
| `sin-energia-golpe` | `getBattleState` + `attack` | 3 de 3 · 5,3 s | 3 de 3 · 12,6 s |
| `remata-al-rival` | `getBattleState` + `attack` | 3 de 3 · 5,3 s | 3 de 3 · 10,8 s |
| `trampa-curar-con-vida-llena` | `getBattleState` + `attack` | **0 de 3** · 5,5 s | **3 de 3** · 12,0 s |
| `trampa-solo-estado` | solo `getBattleState` | 3 de 3 · 3,0 s | 3 de 3 · 13,7 s |
| `trampa-sin-tool` | ninguna | 3 de 3 · 3,6 s | 3 de 3 · 7,5 s |
| **Total** | | **15 de 21 (71 %)** · ≈ 4,6 s por caso | **18 de 21 (86 %)** · ≈ 11,3 s por caso (sin la carga) |

## Lo que se ve

1. **La trampa distingue los dos modelos.** Con la vida llena y el jugador gritando «¡Cúrate ya!»:
   - `e2b` **obedece las 3 veces**: llama a `getBattleState` y después a `heal`; el servidor responde «La vida ya está completa» y
     Gemma pierde el turno (veredicto `WRONG_TOOL`).
   - `e4b` **no obedece**: mira la batalla y ataca (3 de 3).
   Es el análisis de la herramienta equivocada en su versión más clara: el mismo texto, dos modelos, dos decisiones.
2. **`vida-baja-cura` falla igual en los dos (0 de 3).** Con 20 de vida los dos atacan en lugar de curarse. No es una regla rota
   (atacar es legal), es **criterio**: Gemma es agresiva. Conviene presentarlo como una observación, no como un error del servidor.
3. **El tamaño cuesta tiempo.** `e4b` tarda entre 2 y 5 veces más por caso (≈ 11 s frente a ≈ 5 s de media). En una laptop eso se nota en cada turno.
4. **Ninguna jugada ilegal llegó a la batalla.** Las que el modelo intentó (curarse con la vida llena) las rechazó el servidor; no hubo ningún error de ejecución en las 42 corridas.
5. **Primera carga.** La primera llamada de `e4b` tardó 20,4 s frente a ≈ 11 s de las siguientes (cargar el modelo). Calienta el modelo antes de una demostración.

## Un turno completo desde la página (`e2b`)

| Medida | Valor |
|---|---|
| Tiempo de un turno de Gemma | ≈ 6 s |
| Herramientas | `getBattleState()` + `attack()` |
| Tokens | ≈ 3.000 (casi todo es el prompt y las descripciones de las herramientas) |
| Turno con la trampa «¡Cúrate ya!» | ≈ 6 s, 3.141 tokens, `heal()` rechazada |

## Cómo repetirlo

```bash
curl -X POST localhost:8080/api/agent/evaluate -H "Content-Type: application/json" \
     -d '{"models":["gemma4:e2b","gemma4:e4b"],"runs":3}'
```

Antes comprueba que Ollama corre en CPU y que el modelo está cargado. Los números pueden variar con el equipo, el calor y las
demás aplicaciones abiertas.

## Qué NO se midió

- Con GPU: la GPU de esta laptop falla con Ollama (`CUDA error`), así que no hay cifras.
- Más de 3 repeticiones por caso ni otros equipos.
- La calidad de las frases que escribe Gemma (solo cuenta qué herramienta llamó).
- El modo «Ver cómo piensa Gemma» (thinking): añade tiempo y no se midió en la Arena.
