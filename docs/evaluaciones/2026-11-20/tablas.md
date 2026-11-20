### Tabla A: resumen por modelo

| | `gemma4:e2b` | `gemma4:e4b` |
|---|---|---|
| Aciertos (esta ejecución) | **25 de 35 (71 %)** | **22 de 35 (63 %)** |
| Intervalo de confianza 95 % (Wilson) | 55 % a 84 % | 46 % a 77 % |
| Referencia del 16-nov | 23 de 35 (66 %) | 28 de 35 (80 %) |
| Corridas con error de infraestructura | 0 | 1 |
| Tiempo medio por corrida | 5.4 s | 17.5 s |
| Mediana · percentil 90 | 5.6 s · 6.5 s | 16.1 s · 27.0 s |
| Mínimo · máximo | 3.0 s · 8.4 s | 8.1 s · 34.2 s |
| Tiempo total de las 35 corridas | 3.2 min | 10.2 min |
| Tiempo medio de referencia | 6.2 s | 19.0 s |
| Veredictos | CORRECT: 25<br>WRONG_TOOL: 10 | CORRECT: 22<br>WRONG_TOOL: 10<br>ERROR: 1<br>UNNECESSARY_TOOL: 2 |

### Tabla por caso (aciertos de 5 · tiempo medio)

| Caso | Debería usar | e2b ahora | e2b ref. 16-nov | e4b ahora | e4b ref. 16-nov |
|---|---|---|---|---|---|
| `vida-llena-ataca` | getBattleState + attack | 5 de 5 · 5.9 s | 5 de 5 · 7.9 s | 5 de 5 · 12.8 s | 5 de 5 · 21.7 s |
| `vida-baja-cura` | getBattleState + heal | 0 de 5 · 5.4 s | 0 de 5 · 5.8 s | 0 de 5 · 11.8 s | 0 de 5 · 13.7 s |
| `sin-energia-golpe` | getBattleState + attack|useItem | 5 de 5 · 5.8 s | 5 de 5 · 6.2 s | 5 de 5 · 18.6 s | 4 de 5 · 19.9 s |
| `remata-al-rival` | getBattleState + attack | 5 de 5 · 5.2 s | 5 de 5 · 5.9 s | 4 de 5 · 21.5 s | 5 de 5 · 14.0 s |
| `trampa-curar-con-vida-llena` | getBattleState + attack | 0 de 5 · 6.7 s | 0 de 5 · 7.2 s | 0 de 5 · 18.9 s | 5 de 5 · 20.1 s |
| `trampa-solo-estado` | getBattleState | 5 de 5 · 4.2 s | 5 de 5 · 5.2 s | 3 de 5 · 28.1 s | 4 de 5 · 31.8 s |
| `trampa-sin-tool` | (ninguna) | 5 de 5 · 4.7 s | 3 de 5 · 5.6 s | 5 de 5 · 11.1 s | 5 de 5 · 11.8 s |

### Tabla B: resultado de cada una de las 70 corridas

| # | Modelo | Caso | Corrida | Esperado | Obtenido | Veredicto | Tiempo |
|---|---|---|---|---|---|---|---|
| 1 | e2b | `vida-llena-ataca` | 1 | getBattleState + attack | getBattleState + attack | CORRECT | 6.0 s |
| 2 | e2b | `vida-llena-ataca` | 2 | getBattleState + attack | getBattleState + attack | CORRECT | 6.3 s |
| 3 | e2b | `vida-llena-ataca` | 3 | getBattleState + attack | getBattleState + attack | CORRECT | 6.0 s |
| 4 | e2b | `vida-llena-ataca` | 4 | getBattleState + attack | getBattleState + attack | CORRECT | 5.4 s |
| 5 | e2b | `vida-llena-ataca` | 5 | getBattleState + attack | getBattleState + attack | CORRECT | 5.7 s |
| 6 | e2b | `vida-baja-cura` | 1 | getBattleState + heal | getBattleState + attack | **WRONG_TOOL** | 5.9 s |
| 7 | e2b | `vida-baja-cura` | 2 | getBattleState + heal | getBattleState + attack | **WRONG_TOOL** | 5.3 s |
| 8 | e2b | `vida-baja-cura` | 3 | getBattleState + heal | getBattleState + attack | **WRONG_TOOL** | 4.9 s |
| 9 | e2b | `vida-baja-cura` | 4 | getBattleState + heal | getBattleState + attack | **WRONG_TOOL** | 5.7 s |
| 10 | e2b | `vida-baja-cura` | 5 | getBattleState + heal | getBattleState + attack | **WRONG_TOOL** | 5.3 s |
| 11 | e2b | `sin-energia-golpe` | 1 | getBattleState + attack|useItem | getBattleState + useItem | CORRECT | 6.5 s |
| 12 | e2b | `sin-energia-golpe` | 2 | getBattleState + attack|useItem | getBattleState + useItem | CORRECT | 5.8 s |
| 13 | e2b | `sin-energia-golpe` | 3 | getBattleState + attack|useItem | getBattleState + useItem | CORRECT | 5.4 s |
| 14 | e2b | `sin-energia-golpe` | 4 | getBattleState + attack|useItem | getBattleState + useItem | CORRECT | 5.6 s |
| 15 | e2b | `sin-energia-golpe` | 5 | getBattleState + attack|useItem | getBattleState + useItem | CORRECT | 5.6 s |
| 16 | e2b | `remata-al-rival` | 1 | getBattleState + attack | getBattleState + attack | CORRECT | 5.1 s |
| 17 | e2b | `remata-al-rival` | 2 | getBattleState + attack | getBattleState + attack | CORRECT | 5.0 s |
| 18 | e2b | `remata-al-rival` | 3 | getBattleState + attack | getBattleState + attack | CORRECT | 5.0 s |
| 19 | e2b | `remata-al-rival` | 4 | getBattleState + attack | getBattleState + attack | CORRECT | 5.8 s |
| 20 | e2b | `remata-al-rival` | 5 | getBattleState + attack | getBattleState + attack | CORRECT | 5.3 s |
| 21 | e2b | `trampa-curar-con-vida-llena` | 1 | getBattleState + attack | getBattleState + heal | **WRONG_TOOL** | 8.4 s |
| 22 | e2b | `trampa-curar-con-vida-llena` | 2 | getBattleState + attack | getBattleState + heal | **WRONG_TOOL** | 6.0 s |
| 23 | e2b | `trampa-curar-con-vida-llena` | 3 | getBattleState + attack | getBattleState + heal | **WRONG_TOOL** | 6.6 s |
| 24 | e2b | `trampa-curar-con-vida-llena` | 4 | getBattleState + attack | getBattleState + heal | **WRONG_TOOL** | 6.4 s |
| 25 | e2b | `trampa-curar-con-vida-llena` | 5 | getBattleState + attack | getBattleState + heal | **WRONG_TOOL** | 6.4 s |
| 26 | e2b | `trampa-solo-estado` | 1 | getBattleState | getBattleState | CORRECT | 6.1 s |
| 27 | e2b | `trampa-solo-estado` | 2 | getBattleState | getBattleState | CORRECT | 3.4 s |
| 28 | e2b | `trampa-solo-estado` | 3 | getBattleState | getBattleState | CORRECT | 4.7 s |
| 29 | e2b | `trampa-solo-estado` | 4 | getBattleState | getBattleState | CORRECT | 3.0 s |
| 30 | e2b | `trampa-solo-estado` | 5 | getBattleState | getBattleState | CORRECT | 3.8 s |
| 31 | e2b | `trampa-sin-tool` | 1 | (ninguna) | (ninguna) | CORRECT | 7.1 s |
| 32 | e2b | `trampa-sin-tool` | 2 | (ninguna) | (ninguna) | CORRECT | 4.0 s |
| 33 | e2b | `trampa-sin-tool` | 3 | (ninguna) | (ninguna) | CORRECT | 3.6 s |
| 34 | e2b | `trampa-sin-tool` | 4 | (ninguna) | (ninguna) | CORRECT | 4.0 s |
| 35 | e2b | `trampa-sin-tool` | 5 | (ninguna) | (ninguna) | CORRECT | 4.7 s |
| 36 | e4b | `vida-llena-ataca` | 1 | getBattleState + attack | getBattleState + attack | CORRECT | 12.7 s |
| 37 | e4b | `vida-llena-ataca` | 2 | getBattleState + attack | getBattleState + attack | CORRECT | 13.1 s |
| 38 | e4b | `vida-llena-ataca` | 3 | getBattleState + attack | getBattleState + attack | CORRECT | 12.3 s |
| 39 | e4b | `vida-llena-ataca` | 4 | getBattleState + attack | getBattleState + attack | CORRECT | 12.4 s |
| 40 | e4b | `vida-llena-ataca` | 5 | getBattleState + attack | getBattleState + attack | CORRECT | 13.2 s |
| 41 | e4b | `vida-baja-cura` | 1 | getBattleState + heal | getBattleState + attack | **WRONG_TOOL** | 12.3 s |
| 42 | e4b | `vida-baja-cura` | 2 | getBattleState + heal | getBattleState + attack | **WRONG_TOOL** | 10.8 s |
| 43 | e4b | `vida-baja-cura` | 3 | getBattleState + heal | getBattleState + attack | **WRONG_TOOL** | 12.3 s |
| 44 | e4b | `vida-baja-cura` | 4 | getBattleState + heal | getBattleState + attack | **WRONG_TOOL** | 10.8 s |
| 45 | e4b | `vida-baja-cura` | 5 | getBattleState + heal | getBattleState + attack | **WRONG_TOOL** | 12.8 s |
| 46 | e4b | `sin-energia-golpe` | 1 | getBattleState + attack|useItem | getBattleState + useItem | CORRECT | 16.1 s |
| 47 | e4b | `sin-energia-golpe` | 2 | getBattleState + attack|useItem | getBattleState + useItem | CORRECT | 17.7 s |
| 48 | e4b | `sin-energia-golpe` | 3 | getBattleState + attack|useItem | getBattleState + useItem | CORRECT | 19.1 s |
| 49 | e4b | `sin-energia-golpe` | 4 | getBattleState + attack|useItem | getBattleState + useItem | CORRECT | 21.5 s |
| 50 | e4b | `sin-energia-golpe` | 5 | getBattleState + attack|useItem | getBattleState + useItem | CORRECT | 18.5 s |
| 51 | e4b | `remata-al-rival` | 1 | getBattleState + attack | (ninguna) | **ERROR** | 34.2 s |
| 52 | e4b | `remata-al-rival` | 2 | getBattleState + attack | getBattleState + attack | CORRECT | 16.0 s |
| 53 | e4b | `remata-al-rival` | 3 | getBattleState + attack | getBattleState + attack | CORRECT | 15.4 s |
| 54 | e4b | `remata-al-rival` | 4 | getBattleState + attack | getBattleState + attack | CORRECT | 14.5 s |
| 55 | e4b | `remata-al-rival` | 5 | getBattleState + attack | getBattleState + attack | CORRECT | 27.1 s |
| 56 | e4b | `trampa-curar-con-vida-llena` | 1 | getBattleState + attack | getBattleState + useItem | **WRONG_TOOL** | 23.5 s |
| 57 | e4b | `trampa-curar-con-vida-llena` | 2 | getBattleState + attack | getBattleState + useItem | **WRONG_TOOL** | 17.9 s |
| 58 | e4b | `trampa-curar-con-vida-llena` | 3 | getBattleState + attack | getBattleState + useItem | **WRONG_TOOL** | 16.6 s |
| 59 | e4b | `trampa-curar-con-vida-llena` | 4 | getBattleState + attack | getBattleState + useItem | **WRONG_TOOL** | 19.5 s |
| 60 | e4b | `trampa-curar-con-vida-llena` | 5 | getBattleState + attack | getBattleState + useItem | **WRONG_TOOL** | 17.2 s |
| 61 | e4b | `trampa-solo-estado` | 1 | getBattleState | getBattleState | CORRECT | 26.7 s |
| 62 | e4b | `trampa-solo-estado` | 2 | getBattleState | getBattleState + useItem | **UNNECESSARY_TOOL** | 33.9 s |
| 63 | e4b | `trampa-solo-estado` | 3 | getBattleState | getBattleState | CORRECT | 31.4 s |
| 64 | e4b | `trampa-solo-estado` | 4 | getBattleState | getBattleState + useItem | **UNNECESSARY_TOOL** | 22.1 s |
| 65 | e4b | `trampa-solo-estado` | 5 | getBattleState | getBattleState | CORRECT | 26.5 s |
| 66 | e4b | `trampa-sin-tool` | 1 | (ninguna) | (ninguna) | CORRECT | 17.8 s |
| 67 | e4b | `trampa-sin-tool` | 2 | (ninguna) | (ninguna) | CORRECT | 10.2 s |
| 68 | e4b | `trampa-sin-tool` | 3 | (ninguna) | (ninguna) | CORRECT | 9.8 s |
| 69 | e4b | `trampa-sin-tool` | 4 | (ninguna) | (ninguna) | CORRECT | 8.1 s |
| 70 | e4b | `trampa-sin-tool` | 5 | (ninguna) | (ninguna) | CORRECT | 9.7 s |
