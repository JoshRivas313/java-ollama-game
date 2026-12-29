# Base de datos

[Volver al README](../README.md)

SQLite, en un solo archivo (`arena.db`). Flyway crea las tablas al arrancar.

| Tabla | Qué guarda |
|---|---|
| `battle_results` | Cada batalla terminada: quién ganó, rondas y vida final |
| `measurements` | Resultado de cada evaluación, por modelo y caso |
| `measurement_runs` | Cada repetición: qué herramientas se esperaban y cuáles usó |

La batalla en curso **no** se guarda: vive en memoria. Las batallas de prueba de una evaluación tampoco cuentan en el marcador.

`measurements` y `measurement_runs` se relacionan por `batch`, `model` y `case_name`, sin clave foránea, porque las mediciones antiguas solo tienen el resumen.

## Migraciones

Están en [`src/main/resources/db/migration`](../src/main/resources/db/migration). Una migración ya aplicada no se edita; se añade otra.

| Archivo | Qué hace |
|---|---|
| `V1` | Crea el marcador |
| `V2` | Crea las mediciones |
| `V3` | Carga la medición del 16 de noviembre |
| `V4` | Crea el detalle de cada repetición |

## Mirar los datos

```bash
sqlite3 -readonly arena.db "select winner, rounds, finished_at from battle_results"
```
