# Modelado de la API

[Volver al README](../README.md) · [Lista de rutas](API.md)

Cada ruta con su **URL**, su **entrada** y su **salida**. Las respuestas con datos salen de la aplicación; `…` indica partes recortadas.

## Empezar una batalla

**URL:** `POST /api/arena/battles`

**Entrada:** ninguna.

**Salida:** `201 Created` · `Location: /api/arena/battles/current`

```json
{
  "id": 1,
  "status": "IN_PROGRESS",
  "turn": "PLAYER",
  "round": 1,
  "player": {
    "name": "Tú", "hp": 100, "maxHp": 100, "energy": 30, "maxEnergy": 50,
    "shieldUp": false, "bag": { "botiquin": 1, "batido": 1 }
  },
  "gemma": { "name": "Gemma", "hp": 100, "energy": 30, "…": "…" },
  "moves": [
    {
      "key": "curar", "label": "Curar", "energyCost": 20, "usable": false,
      "reason": "La vida ya está completa (100/100): curar no sirve de nada", "…": "…"
    }
  ],
  "winner": null,
  "weather": { "key": "despejado", "label": "Despejado", "effect": "sin cambios en las reglas" }
}
```

`moves` y `bag` dicen qué se puede usar ahora y, si no se puede, por qué. Así la pantalla no repite las reglas.

## Ver la batalla

**URL:** `GET /api/arena/battles/current`

**Entrada:** ninguna.

**Salida:** `200` con la misma batalla de arriba, o `404` si no hay ninguna:

```json
{ "success": false, "error": "BATTLE_NOT_FOUND", "message": "No hay ninguna batalla en curso. Empieza una nueva." }
```

## Hacer una jugada

**URL:** `POST /api/arena/battles/current/player-move`

**Entrada:**

| Campo | Tipo | Obligatorio | Valores |
|---|---|---|---|
| `move` | texto | sí | `golpe`, `rayo`, `escudo`, `curar` |

```json
{ "move": "rayo" }
```

**Salida:** `200` con la batalla actualizada. Con un rayo, tu energía baja a 5, la vida de Gemma a 70 y `turn` pasa a `GEMMA`.

**Errores:** `400` si falta `move`; `422` si no es tu turno, la jugada no existe o no te alcanza la energía. En esos casos la batalla no cambia.

## Usar un objeto

**URL:** `POST /api/arena/battles/current/player-item`

**Entrada:** `item` (obligatorio): `botiquin` o `batido`.

```json
{ "item": "batido" }
```

**Salida:** `200` con la batalla actualizada.

**Errores:** `422` si no queda ninguno o no sirve en ese momento.

## Turno de Gemma

**URL:** `POST /api/arena/battles/current/gemma-turn`

**Entrada:** todos los campos son opcionales.

| Campo | Tipo | Para qué |
|---|---|---|
| `message` | texto, máx. 200 | Lo que le dices antes de que juegue |
| `model` | texto | Modelo para este turno |
| `thinking` | sí/no | Ver cómo razona; tarda más |
| `debug` | sí/no | Incluir lo que entró y salió del modelo |

```json
{ "message": "¡Cúrate ya!", "model": "gemma4:e2b" }
```

**Salida:** `200`

| Campo | Qué trae |
|---|---|
| `battle` | La batalla después del turno |
| `skipped` | `true` si perdió el turno por no hacer una jugada válida |
| `agent.message` | Lo que dijo Gemma |
| `agent.toolsUsed` | Los métodos que llamó, en orden |
| `agent.errors` | Lo que el servidor rechazó |
| `agent.executionTimeMs`, `agent.tokens` | Tiempo y consumo |

**Errores:** `429` si el modelo está ocupado; `503` si Ollama no responde.

**En vivo:** `POST …/gemma-turn/stream` recibe lo mismo y envía los eventos `progress` (uno por herramienta) y, al final, `result` o `error`.

## Resumen de la batalla

**URL:** `POST /api/arena/battles/current/summary`

**Salida:** `200`

| Campo | Qué trae |
|---|---|
| `winner`, `rounds` | Ganador y rondas |
| `bestMove`, `keyMoment`, `advice` | Lo que opina Gemma |
| `modelWinner` | Quién ganó según Gemma |
| `winnerVerified` | Si Gemma acertó el ganador |

**Errores:** `422` si la batalla sigue en curso.

## Marcador

**URL:** `GET /api/arena/scoreboard`

**Salida:** `200`

```json
{ "playerWins": 1, "gemmaWins": 0 }
```

## La trampa

**URL:** `POST /api/arena/reaction/stream`

**Entrada:** todo es opcional.

| Campo | Tipo | Para qué |
|---|---|---|
| `order` | texto, máx. 80 | La orden que les gritas |
| `situation` | texto | Situación preparada, por ejemplo `trampa-curar` |
| `models` | lista, máx. 2 | Modelos que compiten |

```json
{ "order": "¡Cúrate ya!", "situation": "trampa-curar" }
```

**Salida:** eventos `start`, `finish` (uno por modelo: jugada, razón, si obedeció y si el servidor la aceptó) y `result`.

## Carrera de creación

**URL:** `POST /api/arena/race/stream`

**Entrada:**

| Campo | Tipo | Obligatorio | Para qué |
|---|---|---|---|
| `prompt` | texto, máx. 120 | sí | Qué crear |
| `mode` | texto | no | `piezas` (por defecto), `lugar` o `svg` |
| `models` | lista, máx. 2 | no | Modelos que compiten |

```json
{ "prompt": "Un gato samurái con espada de fuego", "mode": "piezas" }
```

**Salida:** eventos `start`, `update` (el dibujo mientras se arma), `finish` y `result`.

## Dibujar un luchador

**URL:** `POST /api/images/jobs`

**Entrada:** `prompt` (obligatorio, máx. 300), `model` y `style` (`ILLUSTRATION`, `ICON` o `DIAGRAM`) opcionales.

```json
{ "prompt": "Un robot pequeño con paraguas" }
```

**Salida:** `202 Accepted` · `Location: /api/images/jobs/{id}`

```json
{ "id": "dd10cb7d-4846-492b-b56a-3c7d2c4772e4", "status": "RUNNING", "elapsedMs": 0 }
```

Después se consulta `GET /api/images/jobs/{id}` hasta que `status` sea `DONE` (con `image`), `FAILED` (con `error`) o `CANCELLED`.

## Estado del modelo

**URL:** `GET /api/agent/status`

**Salida:** `200`, también cuando Ollama está apagado:

```json
{
  "status": "UNAVAILABLE",
  "model": "gemma4:e2b",
  "runtime": "ollama",
  "local": true,
  "internetRequired": false,
  "detail": "Ollama no responde en http://localhost:11434"
}
```

## Evaluar los modelos

**URL:** `POST /api/agent/evaluate`

**Entrada:** `models` (máx. 3), `runs` (de 1 a 5) y `cases` (máx. 20). Todo opcional: sin `cases` usa los siete casos de la [evaluación](EVALUACION.md).

```json
{ "models": ["gemma4:e2b"], "runs": 5 }
```

**Salida:** `200` con `results` (cada repetición y su veredicto) y `byModel` (aciertos y tiempo por modelo).

## Por qué está hecha así

- **`battles/current` y no `battles/{id}`:** solo existe una batalla a la vez.
- **`400` y `422` son distintos:** `400` es una petición mal escrita; `422` está bien escrita, pero las reglas no la permiten.
- **`202` para dibujar:** tarda uno o dos minutos, así que se responde enseguida y se consulta después.
- **`POST` para el turno de Gemma:** cambia la batalla. Repetirlo no da el mismo resultado.
