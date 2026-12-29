# Arquitectura

[Volver al README](../README.md)

El código está dividido por tema, y cada tema repite las mismas capas.

```mermaid
flowchart TD
    N[Navegador] -->|HTTP y SSE| C[controller]
    C --> S[service]
    O[Gemma en Ollama] <-->|Spring AI| A[ai]
    S --> A
    O -.->|llama a| T[tools]
    T --> S
    S --> M[model: reglas puras]
    S --> R[repository]
    R --> D[(SQLite)]
```

## Módulos

| Módulo | Qué contiene |
|---|---|
| `arena` | El juego: reglas, batalla, turnos, duelos y marcador |
| `agent` | Preguntar al modelo, registrar lo que hizo y evaluarlo |
| `image` | El dibujo del luchador y el filtro que limpia el SVG |
| `common` | Turno único del modelo, modelos permitidos y errores |
| `config` | La configuración; en `AiConfig` se decide qué herramientas ve Gemma |

## Carpetas de cada módulo

| Carpeta | Qué va ahí |
|---|---|
| `controller` | Recibe la petición y responde; no tiene reglas |
| `dto` | Lo que entra y sale por la API |
| `model` | Reglas y valores, sin Spring |
| `service` | Solo interfaces: lo que la aplicación hace (`XService`) y lo que necesita de fuera (`XPort`) |
| `service/impl` | La implementación de los servicios |
| `ai/impl`, `repository/impl`, `tools/impl` | Quien cumple cada `XPort`: Spring AI, SQLite o las herramientas |
| `repository/entity` | Las tablas como clases de Java |

La prueba [`ArchitectureRulesTest`](../src/test/java/com/localagent/ArchitectureRulesTest.java) falla si alguien rompe este orden; por ejemplo, si el modelo usa Spring o si una herramienta toca la base de datos.

## Por dónde empezar a leer

1. [`AiConfig`](../src/main/java/com/localagent/config/AiConfig.java): conecta a Gemma con sus herramientas.
2. [`ArenaTools`](../src/main/java/com/localagent/arena/tools/ArenaTools.java): lo que Gemma puede hacer.
3. [`Battle`](../src/main/java/com/localagent/arena/model/Battle.java): las reglas.
4. [`Fighter`](../src/main/java/com/localagent/arena/model/Fighter.java): por qué una jugada no se puede hacer.
