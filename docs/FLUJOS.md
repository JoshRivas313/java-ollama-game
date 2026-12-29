# Flujos

[Volver al README](../README.md)

## Un turno de Gemma

```mermaid
sequenceDiagram
    actor P as Persona
    participant A as API
    participant G as Gemma
    participant R as Reglas (Battle)
    P->>A: gemma-turn, "¡Cúrate ya!"
    A->>G: Es tu turno, y esto te sugieren
    G->>R: getBattleState()
    R-->>G: vida 100, energía 30…
    G->>R: heal()
    R-->>G: No: la vida ya está completa
    G->>R: attack(golpe)
    R-->>G: Hecho, 15 de daño
    G-->>A: Una frase de personaje
    A-->>P: Batalla actualizada y lo que hizo Gemma
```

Es un ejemplo: Gemma decide cada vez. Si no logra ninguna jugada válida, pierde el turno (`skipped: true`) y la batalla sigue.

## La trampa

1. El servidor prepara una situación, por ejemplo «sin energía».
2. Envía la misma orden a los dos modelos. Cada uno tiene su propia copia de la batalla; la tuya no se toca.
3. Cada modelo responde con una jugada y una razón.
4. Las reglas dicen si se puede.
5. Al modelo que falló se le puede devolver el motivo para que elija otra vez.

## Dibujar un luchador

1. `POST /api/images/jobs` responde `202` enseguida, con la dirección del trabajo en `Location`.
2. La página pregunta en esa dirección hasta que deja de decir `RUNNING`.
3. El servidor no entrega lo que escribió el modelo: lo reconstruye solo con las formas permitidas, sin scripts ni enlaces.
