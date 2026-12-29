# Instalación

[Volver al README](../README.md)

## Qué necesitas

- Java 21 o superior.
- Maven.
- [Ollama](https://ollama.com) con un modelo Gemma que sepa usar herramientas.

## Pasos

```bash
ollama pull gemma4:e2b     # 7,2 GB
ollama pull gemma4:e4b     # 9,6 GB, opcional: solo para el duelo de modelos
mvn package
java -jar target/arena-gemma-spring-ai-0.1.0.jar
```

Abre http://localhost:8080. No abras `index.html` como archivo: la página necesita al servidor.

## Configuración

Se hace con variables de entorno y ninguna es obligatoria. Hay una plantilla en [`.env.example`](../.env.example); la aplicación no lee ese archivo sola, tienes que exportar las variables.

| Variable | Por defecto | Para qué |
|---|---|---|
| `OLLAMA_URL` | `http://localhost:11434` | Dónde está Ollama |
| `OLLAMA_MODEL` | `gemma4:e2b` | Modelo que se usa si la petición no dice otro |
| `AGENT_ALLOWED_MODELS` | `gemma4:e2b,gemma4:e4b` | Modelos que se pueden pedir |
| `AGENT_MAX_CONCURRENT` | `1` | Consultas a la vez; las demás reciben `429` |
| `AGENT_QUEUE_WAIT` | `2s` | Cuánto espera una consulta antes de rechazarse |
| `AGENT_WARMUP` | `true` | Carga el modelo al arrancar |
| `OLLAMA_KEEP_ALIVE` | `30m` | Cuánto queda el modelo en memoria |
| `LOCALAGENT_DB` | `arena.db` | Archivo de SQLite |
| `SERVER_ADDRESS` | `127.0.0.1` | Solo este equipo: la API no tiene contraseña |
| `SERVER_PORT` | `8080` | Puerto |
| `SWAGGER_ENABLED` | `true` | Documentación interactiva |

Para ver un costo **estimado** de cada turno frente a la nube: `AGENT_LOCAL_POWER_WATTS`, `AGENT_ELECTRICITY_PER_KWH`, `AGENT_CLOUD_INPUT_PER_MILLION`, `AGENT_CLOUD_OUTPUT_PER_MILLION` y `AGENT_PRICING_CURRENCY`. Las tarifas las pones tú; sin ellas no se muestra nada.

## Si algo falla

| Qué ves | Qué hacer |
|---|---|
| «modelo no disponible» | Abre Ollama y comprueba con `ollama list` que el modelo está descargado |
| «El modelo está ocupado» | Hay otra consulta en marcha; espera a que termine |
| El primer turno tarda mucho | El modelo se está cargando en memoria; los siguientes van más rápido |
| Ollama se cuelga o dice `CUDA error` | Úsalo sin GPU, como se explica abajo |

### Ollama sin GPU

En Linux, macOS o Git Bash:

```bash
CUDA_VISIBLE_DEVICES=-1 OLLAMA_LLM_LIBRARY=cpu OLLAMA_NUM_GPU=0 ollama serve
```

En PowerShell:

```powershell
$env:CUDA_VISIBLE_DEVICES="-1"; $env:OLLAMA_LLM_LIBRARY="cpu"; $env:OLLAMA_NUM_GPU="0"; ollama serve
```

Con Ollama 0.40 hacen falta las tres variables. En Windows cierra antes el icono de Ollama de la bandeja, porque si no vuelve a arrancar con la GPU. `ollama ps` debe decir `100% CPU`.

## Pruebas

```bash
mvn test
node --test src/test/js/app.test.mjs
```

Usan un modelo simulado: no necesitan Ollama.
