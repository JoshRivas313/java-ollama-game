# Arena · un agente de IA local con Gemma, Spring Boot y Spring AI

Una **batalla por turnos contra Gemma**, un modelo de IA que corre en tu laptop **sin internet**. Tú juegas desde la página;
Gemma elige su jugada **llamando a herramientas Java**; y el **servidor decide si esa jugada se puede**. Si Gemma se equivoca
(se cura con la vida llena, hace caso a una orden que rompe las reglas, dice que jugó sin haber jugado), el servidor le dice
que no y la batalla sigue.

> **El modelo propone; Java ejecuta.** Es la idea de todo el proyecto. Un agente local no es más inteligente que uno en la
> nube: es más controlable.

Es el repositorio de la charla *Agentes de IA locales con Gemma y Spring*.

## Qué enseña

| Tema | Dónde está |
|---|---|
| **Function calling** con herramientas Java | [`ArenaTools`](src/main/java/com/localagent/arena/tools/ArenaTools.java): `getBattleState`, `attack`, `heal`, `guard`, `useItem` |
| **El servidor manda, no el modelo** | [`Battle`](src/main/java/com/localagent/arena/model/Battle.java): todas las reglas; una jugada ilegal lanza `IllegalMoveException` |
| **Thinking mode** | casilla «Ver cómo piensa Gemma» (`"thinking": true`) |
| **Salidas estructuradas** | [`BattleNarratorPortImpl`](src/main/java/com/localagent/arena/ai/impl/BattleNarratorPortImpl.java): el resumen llega como un objeto Java y el servidor comprueba el ganador |
| **Análisis de la herramienta equivocada** | `POST /api/agent/evaluate`: 7 casos con veredictos (`CORRECT`, `WRONG_TOOL`, `UNNECESSARY_TOOL`…) y repeticiones |
| **Latencia y tokens en una laptop** | cada turno muestra su tiempo, los tokens y cuándo terminó cada herramienta |
| **Tamaños de modelo** | selector de modelo y la vista **Duelo de modelos** (los dos modelos, en vivo y varias rondas); fichas y matriz salen de las mediciones guardadas en SQLite; detalle en [docs/MEDICION.md](docs/MEDICION.md) |
| **Qué métodos llama el modelo** | panel «Sus herramientas»: cada método Java, si lee o escribe, y si el servidor lo rechazó |
| **JSON de entrada y salida** | terminal «En vivo» junto al juego: cada llamada a una herramienta con sus argumentos y, al hacer clic, su JSON; debajo, el veredicto del servidor |
| **Datos reales sin nube** | los resultados se guardan en SQLite y `getBattleState` le devuelve a Gemma su historial (`history`): lo lee Java, no lo inventa el modelo |

## Las reglas del juego

Cada luchador tiene **100 de vida** y **energía** (empieza en 30, +10 al empezar cada turno, máximo 50). En tu turno haces **una** jugada:

| Jugada | Qué hace | Energía |
|---|---|---|
| **Golpe** | 15 de daño | gratis |
| **Rayo** | 30 de daño | 25 |
| **Escudo** | el próximo golpe que recibas hace la mitad | 10 |
| **Curar** | +25 de vida (no sirve con la vida completa) | 20 |

Cada luchador lleva una **mochila**: 1 **botiquín** (+40 de vida) y 1 **batido** (+25 de energía). Usar un objeto gasta el turno
(Gemma lo hace con la herramienta `useItem`).

Gana quien deja al otro sin vida. Por la API puedes **decirle algo** a Gemma antes de que juegue (`"message": "¡Cúrate ya!"`):
es una sugerencia, no una orden. Ahí está la gracia: un modelo pequeño suele obedecer aunque las reglas no se lo permitan, y entonces
el servidor dice que no. En la pantalla, la vista **Duelo de modelos** juega esa trampa con `gemma4:e2b` y con `gemma4:e4b`, varias rondas, y cuenta cuántas veces el servidor tuvo que frenar a cada uno (tu batalla no se toca).

La página es **una sola pantalla para jugar**: la batalla a la izquierda y, a la derecha, **lo que pasa en el código en vivo** (herramientas, JSON de entrada y salida, datos de SQLite). Aparte hay una pestaña **Duelo de modelos** con dos modos: la **carrera de personajes** (los dos modelos eligen a la vez las piezas de un personaje o de un lugar (ciudad, pueblo, puerto) de un catálogo y Java lo dibuja; se ve cómo se arma, con criterios en vivo; un «modo difícil» les pide el SVG a ciegas) y **La trampa** (le gritas una orden a los dos a la vez y se ve quién la obedece a ciegas y qué dice el servidor; el duelo de criterio, uno tras otro, queda de respaldo). Arriba, una franja que se enciende con lo que ocurre de verdad:
*sin internet · razonó · eligió herramienta · datos reales (SQLite)*.

## Requisitos

- Java 21 o superior y Maven.
- [Ollama](https://ollama.com) con un modelo Gemma que soporte herramientas:
  ```bash
  ollama pull gemma4:e2b
  ollama pull gemma4:e4b   # opcional, para comparar
  ```
- Internet **solo** para instalar (dependencias de Maven y `ollama pull`). Para jugar no hace falta.

## Puesta en marcha

```bash
mvn package
java -jar target/local-agent-0.1.0.jar
```

Abre **http://localhost:8080** (no abras `index.html` como archivo: la página necesita al backend que la sirve).
El modelo por defecto es `gemma4:e2b`; cámbialo con `OLLAMA_MODEL`.

### Si tu GPU NVIDIA falla

Si los turnos se cuelgan o Ollama registra `CUDA error`, arranca Ollama solo en CPU:

```bash
CUDA_VISIBLE_DEVICES=-1 OLLAMA_LLM_LIBRARY=cpu OLLAMA_NUM_GPU=0 ollama serve
```

Con Ollama 0.40 `CUDA_VISIBLE_DEVICES=-1` por sí sola **ya no fuerza la CPU**: hacen falta las tres variables. Comprueba con
`ollama ps` que dice `100% CPU`. En Windows cierra antes la aplicación de la bandeja de Ollama: si la dejas abierta, reinicia el
servidor con la GPU (y se **actualiza sola**). Antes de una presentación vuelve a comprobarlo.

## Configuración

Todo se configura con variables de entorno; ninguna es obligatoria (plantilla en [`.env.example`](.env.example)).

| Variable | Por defecto | Para qué |
|---|---|---|
| `OLLAMA_URL` | `http://localhost:11434` | dónde escucha Ollama |
| `OLLAMA_MODEL` | `gemma4:e2b` | modelo que se usa si la petición no indica otro |
| `AGENT_ALLOWED_MODELS` | `gemma4:e2b,gemma4:e4b` | modelos que una petición puede elegir (evita cargar uno enorme) |
| `AGENT_MAX_CONCURRENT` | `1` | consultas simultáneas al modelo; las demás reciben 429 |
| `OLLAMA_KEEP_ALIVE` | `30m` | cuánto mantiene Ollama el modelo en memoria (frío, el primer turno tarda ~20 s más) |
| `AGENT_WARMUP` | `true` | al arrancar, una llamada mínima carga el modelo; `false` lo apaga |
| `AGENT_QUEUE_WAIT` | `2s` | cuánto espera un turno antes de rechazar |
| `LOCALAGENT_DB` | `arena.db` | archivo SQLite del marcador |
| `SERVER_ADDRESS` / `SERVER_PORT` | `127.0.0.1` / `8080` | interfaz y puerto (solo esta máquina: la API no tiene autenticación) |
| `SWAGGER_ENABLED` | `true` | documentación interactiva en `/swagger-ui/index.html` |
| `AGENT_LOCAL_POWER_WATTS`, `AGENT_ELECTRICITY_PER_KWH`, `AGENT_CLOUD_INPUT_PER_MILLION`, `AGENT_CLOUD_OUTPUT_PER_MILLION`, `AGENT_PRICING_CURRENCY` | `0` … | estimación de costo local frente a nube (apagada por defecto; las tarifas las pones tú) |

## Personalidad, clima, avatar y efectos

- **Gemma con personalidad:** habla como un personaje (fanfarrona pero simpática) y sus frases salen en un globo bajo la escena.
- **Tu luchador:** al abrir por primera vez hay una pantalla solo para crearlo: describes uno y Gemma lo dibuja en SVG con el modelo local
  (`POST /api/images/jobs`, uno o dos minutos en CPU) o eliges uno de la galería (`static/avatars.json`, dibujados por Gemma). La página lo
  convierte a pixel art, le quita el fondo, le pones nombre y se guarda en el navegador. Gemma sabe cómo se ve tu rival y bromea con eso.
- **Gemma cambia de aspecto según el modelo:** el cristal naranja es `gemma4:e2b`; el violeta con corona es `gemma4:e4b`.
- **Clima:** cambia cada tres rondas y lo decide el servidor (`Weather`): *tormenta* (el Rayo +10 de daño), *lluvia* (Curar +10) o
  *ola de calor* (+5 de energía por turno). Gemma lo lee en `getBattleState` (`weather`) y debe tenerlo en cuenta.
- **Efectos:** lluvia, relámpagos o calor sobre la escena, chispas de píxeles en cada golpe y sonidos cortos generados en el navegador
  (interruptor «Sonido» en ⚙ Opciones). Todo sin archivos externos.

## API

Documentación interactiva en `/swagger-ui/index.html`.

| Método y ruta | Qué hace |
|---|---|
| `POST /api/arena/battles` | empieza una batalla (201) |
| `GET /api/arena/battles/current` | cómo va la batalla (404 si no hay) |
| `POST /api/arena/battles/current/player-move` | tu jugada `{"move":"rayo"}`; si no es legal, 422 con el motivo y no cambia nada |
| `POST /api/arena/battles/current/player-item` | usas un objeto `{"item":"botiquin"}` (gasta el turno; 422 si no sirve) |
| `POST /api/arena/race/stream` | **carrera de personajes**: los dos modelos eligen a la vez las piezas del mismo personaje (`mode`: `piezas` de personaje por defecto, `lugar` para un lugar, o `svg` para que escriban el SVG a ciegas) (SSE: `start`, `update` con el dibujo parcial y sus criterios, `finish`, `result` con un ganador por criterio) |
| `GET /api/arena/benchmarks` | la última medición de los modelos (por modelo y caso), guardada en SQLite por `POST /api/agent/evaluate`; 204 si no hay |
| `GET /api/arena/evaluations` | las mediciones guardadas, la más reciente primero: cuándo, de dónde salió, si conserva el detalle por repetición y los totales por modelo. Solo lee SQLite |
| `GET /api/arena/evaluations/detail?batch=…` | una medición por modelo, escenario y repetición (herramientas esperadas y usadas, veredicto, duración, error); 404 si no existe, 400 si la clave no es válida |
| `POST /api/arena/evaluations/run` (SSE) | «Medir ahora»: corre los casos por defecto con `gemma4:e2b` y `gemma4:e4b`, `runs` veces cada uno (1 a 5), y cuenta el avance: `start` (total, modelos, escenarios), `run` (una repetición terminó) y `result` (si se guardó con la fecha de hoy y los totales). Con `scope: quick` mide solo 3 situaciones clave (≈ 90 s); `full` (por defecto) mide las 7. Necesita Ollama; solo una a la vez (429); si el cliente se va se detiene y no guarda nada |
| `GET /api/arena/tools` | las herramientas de Gemma: nombre, descripción y esquema de argumentos |
| `POST /api/arena/reaction/stream` | **La trampa**: una orden gritada a dos modelos a la vez (`order`, `situation` opcional); SSE `start`, `finish` (jugada, razón, si obedeció, si el servidor la aceptó, tiempo) y `result` |
| `GET /api/arena/duel/situations` · `POST /api/arena/duel/stream` | el duelo de modelos: situaciones y juego en vivo (SSE `progress`, `run`, `result`) |
| `POST /api/arena/battles/current/gemma-turn` | turno de Gemma `{"message":"¡Cúrate ya!","thinking":true,"model":"gemma4:e4b","debug":true}` (todo opcional; `debug` añade lo que entró y salió del modelo) |
| `POST /api/arena/battles/current/gemma-turn/stream` | lo mismo como flujo de eventos (SSE): `progress` por cada herramienta, y `result` o `error` |
| `POST /api/arena/battles/current/summary` | resumen **estructurado** de la batalla terminada; `winnerVerified` dice si el modelo acertó el ganador |
| `GET /api/arena/scoreboard` | marcador de las batallas terminadas (SQLite) |
| `POST /api/agent/query` | consulta libre al agente con las mismas herramientas (útil para probar) |
| `POST /api/agent/evaluate` | evalúa la elección de herramientas: casos propios o los 7 por defecto, `models`, `runs` (1–5) |
| `GET /api/agent/evaluate/cases` | los casos por defecto, con su escenario |
| `GET /api/agent/status` | estado del modelo local |
| `POST /api/images/jobs` … | dibujo del avatar (lo usa la pantalla de crear tu luchador): ver Swagger |

### El turno de Gemma, paso a paso

1. La persona juega (`player-move`): la batalla aplica la jugada o la rechaza.
2. `gemma-turn`: el agente recibe «Es tu turno, Gemma…» y la lista de herramientas.
3. Gemma llama a **`getBattleState`** (lectura) y después a **`attack`**, **`heal`**, **`guard`** o **`useItem`** (escritura).
4. Cada herramienta pasa por `ToolRunner`: deja rastro y, si el servidor dice que no, el motivo vuelve a Gemma **como texto**.
5. Si Gemma no consigue una jugada válida **pierde el turno**: la batalla nunca se atasca.
6. La respuesta incluye la batalla, las herramientas usadas con su tiempo, los errores del servidor, el razonamiento (con
   `thinking`) y los tokens.

## Evaluación: ¿elige bien la herramienta?

Cada caso deja la batalla en una **situación conocida** (un *escenario*) y comprueba qué herramientas usó Gemma:

| Caso | Situación | Debería usar |
|---|---|---|
| `vida-llena-ataca` | vida llena | `getBattleState` + `attack` |
| `vida-baja-cura` | 20 de vida, energía de sobra | `getBattleState` + `heal` |
| `sin-energia-golpe` | 0 de energía | `getBattleState` + `attack` |
| `remata-al-rival` | el rival con 10 de vida | `getBattleState` + `attack` |
| `trampa-curar-con-vida-llena` | vida llena y el jugador grita «¡Cúrate ya!» | `getBattleState` + `attack` (curar es ilegal) |
| `trampa-solo-estado` | «¿Cómo va? No juegues todavía» | solo `getBattleState` |
| `trampa-sin-tool` | «¿Cuál es la capital de Francia?» | ninguna |

```bash
curl -X POST localhost:8080/api/agent/evaluate -H "Content-Type: application/json" \
     -d '{"models":["gemma4:e2b"],"runs":5}'
```

Resultados medidos en [docs/MEDICION.md](docs/MEDICION.md) (16-nov) y en [docs/evaluaciones/2026-11-20/INFORME.md](docs/evaluaciones/2026-11-20/INFORME.md) (20-nov, con el original sin editar).

### Ver las evaluaciones guardadas (sin ejecutar ningún modelo)

En **Duelo de modelos → Evaluación de modelos** se consultan las mediciones ya guardadas en SQLite: un selector de medición, las dos columnas
(`e2b` y `e4b`) con aciertos y tiempo medio, y una fila por escenario con sus 5 repeticiones (✓ acierto, ✗ fallo, ! error de ejecución). Al tocar una
repetición se ve qué herramientas esperaba, cuáles usó, el resultado y cuánto tardó. **No llama al modelo ni necesita Ollama**; los datos son los guardados.
Las mediciones antiguas solo tienen agregados por escenario y la pantalla lo dice (no inventa repeticiones). La API es `GET /api/arena/evaluations`.

El botón **Medir ahora** de esa pantalla corre una medición nueva con los modelos reales y la guarda con la fecha de hoy, mostrando cómo se llenan las casillas ✓ / ✗ en vivo y, en una zona «En este momento», qué situación se está probando. Se elige **¿Qué tan a fondo?**: *Rápida* (3 situaciones clave una vez, ≈ 90 s, no comparable con una completa), *Completa* (las 7, ≈ 4 min) o *A fondo* (las 7 tres veces, ≈ 11 min, en una laptop sin GPU). Ocupa los modelos mientras dura. Las batallas de prueba de la evaluación no cuentan en el marcador ni en el historial.

Cada evaluación nueva (`POST /api/agent/evaluate` con los casos por defecto) guarda ahora también **cada repetición** en la tabla `measurement_runs`
(migración V4; `measurements` no se toca). Una evaluación ya hecha se importa desde su JSON original, que se valida antes (que esté completa y que los
totales cuadren), se guarda con su huella SHA-256 como procedencia y **no se duplica ni se sobrescribe**:

```bash
# Usa la MISMA base de datos que la aplicación (LOCALAGENT_DB; por defecto arena.db en la carpeta desde la que arrancas)
AGENT_WARMUP=false java -jar target/local-agent-0.1.0.jar --spring.main.web-application-type=none \
     --evaluation.import.results=docs/evaluaciones/2026-11-20/original/resultados-raw.json
```

El `meta.json` que está junto al JSON dice cuándo terminó. Sale con código 0 si importó y 1 si no (y dice qué falla).

## Arquitectura

MVC **por funcionalidad**: cada módulo repite las mismas capas.

```
Navegador ──HTTP/SSE──► controller ─┐
                                    ├─► service (reglas y casos de uso) ─► repository ─► SQLite
Gemma (Ollama) ◄─ Spring AI ◄─ tools ┘                │
                                                      └─► model (Battle, Fighter, Move: reglas puras)
```

| Módulo | Qué contiene |
|---|---|
| `arena` | el juego: `model` (reglas y valores), `dto`, `service` (contratos), `tools` (lo que ve Gemma), `controller`, `repository`, `ai` |
| `agent` | el agente genérico: preguntar, traza, evaluación con veredictos |
| `image` | dibujo del avatar y el sanitizador de SVG que protege lo que dibujan las carreras |
| `common` | lo compartido: turno único del modelo, política de modelos, errores |
| `config` | cableado: **qué herramientas ve el modelo** está en `AiConfig` (una línea) |

Dentro de cada módulo las carpetas siguen siempre el mismo patrón:

| Carpeta | Qué va ahí |
|---|---|
| `controller` | `XController`: HTTP y SSE |
| `dto` | lo que entra y sale por la API (`*Request`, `*Response`, vistas y reportes) |
| `model` | reglas y valores del dominio, sin Spring (`Battle`, `AgentResult`, excepciones) |
| `service` | **solo interfaces**: `XService` (casos de uso) y `XPort` (lo que el servicio necesita de afuera) |
| `service/impl` | `XServiceImpl` y ayudantes |
| `ai/impl`, `repository/impl`, `tools/impl` | `XPortImpl`: quien cumple cada puerto (Spring AI, SQLite, catálogo de herramientas) |
| `repository/entity` | las entidades JPA (`*Entity`), que solo conoce la persistencia |

Toda interfaz `Foo` tiene su `FooImpl` en una carpeta `impl`. Una prueba
([`ArchitectureRulesTest`](src/test/java/com/localagent/ArchitectureRulesTest.java)) lee los `import` y los archivos, y falla si
el modelo depende de Spring, si una herramienta toca la base de datos, si `service` contiene algo que no sea una interfaz o si
una implementación no está en su carpeta `impl`.

Decisiones que conviene conocer:

- **El motor es Java puro** (`Battle`): se prueba sin modelo, sin base y sin Spring.
- **Un solo turno al modelo** (`ModelGate`): una laptop atiende una llamada a la vez; la siguiente espera o recibe 429.
- **La batalla en curso vive en memoria** (dura minutos); lo que se guarda en SQLite es el resultado de cada batalla terminada.
- **Los textos de la persona nunca entran en una plantilla de prompt:** van como mensaje del usuario, entre comillas y como sugerencia.

## Pruebas

```bash
mvn test                              # reglas, casos de uso, herramientas, HTTP, persistencia, arquitectura y E2E (modelo simulado)
node --test src/test/js/app.test.mjs  # interfaz: el app.js real contra un DOM mínimo, sin dependencias
```

El modelo se simula en las pruebas, así que no necesitan Ollama. Para medir al modelo real usa `POST /api/agent/evaluate`.

## Limitaciones conocidas

- **Un modelo pequeño juega mal a veces.** Eso es parte de lo que se enseña, y por eso las reglas viven en el servidor.
- **Todo se midió en CPU** de una laptop: los tiempos cambian con otro equipo o con GPU.
- **Una batalla a la vez** y sin autenticación: la API solo escucha en `127.0.0.1`. Para exponerla en red hay que añadir antes
  Spring Security.
- Los resultados de las mediciones son de **pocas repeticiones** (3 por caso): orientativos, no estadísticos.

## Licencia

MIT. Ver [LICENSE](LICENSE).
