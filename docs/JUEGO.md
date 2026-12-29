# El juego

[Volver al README](../README.md)

Gana quien deja al otro sin vida. Cada luchador empieza con **100 de vida** y **30 de energía**. Recupera 10 de energía al empezar su turno, hasta un máximo de 50.

## Jugadas

En cada turno haces una sola.

| Jugada | Qué hace | Energía |
|---|---|---|
| Golpe | 15 de daño | 0 |
| Rayo | 30 de daño | 25 |
| Escudo | El próximo golpe que recibas hace la mitad | 10 |
| Curar | +25 de vida; no sirve con la vida completa | 20 |

También puedes usar un objeto de la mochila, y eso gasta el turno. Cada uno lleva un **botiquín** (+40 de vida) y un **batido** (+25 de energía).

## Clima

Cambia cada tres rondas y lo decide el servidor.

| Clima | Efecto |
|---|---|
| Tormenta | El rayo hace 10 más de daño |
| Lluvia | Curar recupera 10 más |
| Ola de calor | 5 más de energía por turno |

## Tu luchador

Describe uno y Gemma lo dibuja (uno o dos minutos sin GPU), o elige uno ya hecho.

![Pantalla para crear el luchador](capturas/crear-luchador.png)

## Duelo de modelos

- **La trampa:** gritas una orden a los dos modelos a la vez y se ve quién obedece a ciegas y qué responde el servidor.
- **Carrera de creación:** los dos eligen a la vez las piezas de un personaje o de un lugar, y Java lo dibuja.
