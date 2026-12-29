# API

[Volver al README](../README.md) · [Entrada y salida de cada ruta](MODELADO_API.md)

Base: `http://localhost:8080`. Todo es JSON, salvo las rutas que terminan en `/stream`, que envían eventos en vivo (SSE).

## Batalla

| Método y ruta | Qué hace | Correcto |
|---|---|---|
| `POST /api/arena/battles` | Empieza una batalla | `201` y `Location` |
| `GET /api/arena/battles/current` | Cómo va la batalla | `200` |
| `POST /api/arena/battles/current/player-move` | Haces una jugada | `200` |
| `POST /api/arena/battles/current/player-item` | Usas un objeto | `200` |
| `POST /api/arena/battles/current/gemma-turn` | Juega Gemma | `200` |
| `POST /api/arena/battles/current/gemma-turn/stream` | Lo mismo, viendo cada paso | `200` SSE |
| `POST /api/arena/battles/current/summary` | Resumen de una batalla terminada | `200` |
| `GET /api/arena/scoreboard` | Marcador | `200` |
| `GET /api/arena/tools` | Herramientas que ve Gemma | `200` |

## Duelo de modelos

| Método y ruta | Qué hace | Correcto |
|---|---|---|
| `POST /api/arena/reaction/stream` | La trampa | `200` SSE |
| `POST /api/arena/reaction/retry` | Otra oportunidad al que falló | `200` |
| `POST /api/arena/race/stream` | Carrera de creación | `200` SSE |
| `GET /api/arena/duel/situations` | Situaciones disponibles | `200` |
| `POST /api/arena/duel` | Duelo por rondas | `200` |
| `POST /api/arena/duel/stream` | Duelo por rondas, en vivo | `200` SSE |
| `GET /api/arena/benchmarks` | Última medición guardada | `200`, o `204` si no hay |

## Agente

| Método y ruta | Qué hace | Correcto |
|---|---|---|
| `GET /api/agent/status` | Si el modelo está disponible | `200` |
| `POST /api/agent/query` | Pregunta libre | `200` |
| `POST /api/agent/query/stream` | Pregunta libre, viendo cada paso | `200` SSE |
| `GET /api/agent/evaluate/cases` | Casos de evaluación | `200` |
| `POST /api/agent/evaluate` | Evalúa los modelos | `200` |

## Dibujos

| Método y ruta | Qué hace | Correcto |
|---|---|---|
| `POST /api/images/jobs` | Empieza un dibujo | `202` y `Location` |
| `GET /api/images/jobs/{id}` | Cómo va el dibujo | `200` |
| `DELETE /api/images/jobs/{id}` | Cancela el dibujo | `204` |
| `POST /api/images/create` | Dibuja y espera el resultado | `200` |

## Errores

Todos tienen la misma forma:

```json
{
  "success": false,
  "error": "BUSINESS_RULE_VIOLATION",
  "message": "La vida ya está completa (100/100): curar no sirve de nada"
}
```

| Código | Cuándo |
|---|---|
| `400` | Falta un dato, no tiene el formato correcto o el JSON está mal |
| `404` | No hay batalla en curso, o la ruta o el dibujo no existe |
| `405` | El método no corresponde a esa ruta |
| `415` | El cuerpo no es JSON |
| `422` | Se entiende, pero rompe una regla del juego o pide un modelo no permitido |
| `429` | El modelo está ocupado; `Retry-After` dice cuánto esperar |
| `503` | Ollama no responde |
| `500` | Error inesperado |
