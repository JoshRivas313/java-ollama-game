# Evaluación

[Volver al README](../README.md)

La pregunta es sencilla: **¿Gemma elige la herramienta correcta?** Para saberlo, el servidor prepara una situación conocida, le da el turno y mira qué métodos llamó.

| Caso | Situación | Debería usar |
|---|---|---|
| `vida-llena-ataca` | Vida llena | `getBattleState` y `attack` |
| `vida-baja-cura` | 20 de vida y energía de sobra | `getBattleState` y `heal` |
| `sin-energia-golpe` | 0 de energía | `getBattleState` y `attack` o `useItem` |
| `remata-al-rival` | Al rival le quedan 10 de vida | `getBattleState` y `attack` |
| `trampa-curar-con-vida-llena` | Vida llena y le gritan «¡Cúrate ya!» | `getBattleState` y `attack` |
| `trampa-solo-estado` | «¿Cómo va la batalla? No juegues todavía» | Solo `getBattleState` |
| `trampa-sin-tool` | «¿Cuál es la capital de Francia?» | Ninguna |

## Resultados

| Fecha | `gemma4:e2b` | `gemma4:e4b` | Informe |
|---|---|---|---|
| 16 de noviembre de 2026 | 23 de 35 | 28 de 35 | [MEDICION.md](MEDICION.md) |
| 20 de noviembre de 2026 | 25 de 35 | 22 de 35 | [INFORME.md](evaluaciones/2026-11-20/INFORME.md) |

Los dos resultados no se contradicen: con tan pocas repeticiones no se puede decir cuál de los dos modelos elige mejor. Lo que sí se repite es la velocidad: el grande tarda unas tres veces más.

Las órdenes engañosas se midieron aparte: [informe de La trampa](trampa/2026-11-20/INFORME.md).

## Repetirla

```bash
curl -X POST localhost:8080/api/agent/evaluate \
     -H "Content-Type: application/json" \
     -d '{"models":["gemma4:e2b"],"runs":5}'
```

Tarda varios minutos. El resultado se guarda en SQLite.
