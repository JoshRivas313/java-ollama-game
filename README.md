# Local Agent — NO INTERNET. NO PROBLEM.

Un agente de IA que corre **completamente en tu laptop**: Gemma (vía Ollama) razona, decide qué herramienta ejecutar y
consulta datos reales de un inventario con ventas en SQLite. Ninguna información sale del equipo y funciona con el
Wi-Fi apagado.

Spring Boot 3.5 · Spring AI 1.1 · Ollama · SQLite · MVC por funcionalidad.

## Contenido

1. [Qué hace](#qué-hace)
2. [Requisitos](#requisitos)
3. [Puesta en marcha](#puesta-en-marcha)
4. [Configuración](#configuración)
5. [Interfaz web](#interfaz-web)
6. [API](#api)
7. [Códigos de error](#códigos-de-error)
8. [Arquitectura](#arquitectura)
9. [Pruebas](#pruebas)
10. [Rendimiento esperado](#rendimiento-esperado)
11. [Limitaciones conocidas](#limitaciones-conocidas)

## Qué hace

Casos de uso de una tienda: consultar un producto, ver el stock crítico, resumir las ventas de un día y crear una
orden de reposición. El modelo decide cuál de estas cuatro herramientas usar:

| Herramienta | Tipo | Para qué |
|---|---|---|
| `getProductByName` | lectura | stock y precio de un producto por nombre |
| `getLowStockProducts` | lectura | productos con stock por debajo del mínimo |
| `getSalesSummary` | lectura | ventas del día y producto más vendido |
| `createRestockOrder` | **escritura** | crea una orden que lleva cada producto a un stock objetivo |

La respuesta de la API incluye en `data` el resultado **real** de cada herramienta (no texto del modelo), de modo que
se puede comprobar contra la base de datos lo que el modelo afirma.

## Requisitos

- Java 21 o superior y Maven.
- [Ollama](https://ollama.com) con un modelo Gemma que soporte herramientas:
  ```bash
  ollama pull gemma4:e2b
  ollama pull gemma4:e4b
  ```
- Internet **solo** para instalar: descargar dependencias de Maven la primera vez y el modelo con `ollama pull`.
  Para ejecutar no hace falta.

## Puesta en marcha

```bash
mvn package
OLLAMA_MODEL=gemma4:e2b java -jar target/local-agent-0.1.0.jar
```

Abre **http://localhost:8080** (no abras `index.html` como archivo: la página necesita al backend que la sirve).

### Si tu GPU NVIDIA falla

Si las consultas se cuelgan o Ollama registra `CUDA error`, arranca Ollama solo en CPU:

```bash
CUDA_VISIBLE_DEVICES=-1 OLLAMA_LLM_LIBRARY=cpu OLLAMA_NUM_GPU=0 ollama serve
```

Con Ollama 0.40 `CUDA_VISIBLE_DEVICES=-1` por sí sola **ya no fuerza la CPU**: `ollama ps` mostraba 75 % CPU / 25 % GPU. Con
las tres variables juntas sale `100% CPU`. Comprueba siempre con `ollama ps`.

En Windows, cierra antes la aplicación de la bandeja de Ollama: si la dejas abierta, reinicia el servidor con la GPU.
Ollama también se **actualiza solo**; antes de una presentación comprueba con `ollama ps` que el modelo corre en CPU.

## Configuración

Todo se configura con variables de entorno; ninguna es obligatoria. Hay una plantilla en [`.env.example`](.env.example).

| Variable | Por defecto | Para qué |
|---|---|---|
| `OLLAMA_URL` | `http://localhost:11434` | dónde escucha Ollama |
| `OLLAMA_MODEL` | `gemma4` | modelo que se usa si la consulta no indica otro |
| `AGENT_ALLOWED_MODELS` | `gemma4:e2b,gemma4:e4b` | modelos que una consulta puede elegir (evita cargar uno enorme) |
| `AGENT_MAX_CONCURRENT` | `1` | consultas simultáneas al modelo; las demás reciben 429 |
| `OLLAMA_KEEP_ALIVE` | `30m` | cuánto mantiene Ollama el modelo en memoria sin uso (con el modelo frío la primera pregunta tarda ~20 s más) |
| `AGENT_WARMUP` | `true` | al arrancar, un saludo por la ruta del agente carga el modelo y sus instrucciones; `false` lo apaga |
| `AGENT_QUEUE_WAIT` | `2s` | cuánto espera un turno antes de rechazar |
| `AGENT_STORE_CURRENCY` | `PEN` | moneda de precios y ventas |
| `AGENT_RESTOCK_MAX_QUANTITY_PER_ITEM` | `1000` | máximo de unidades por producto en una orden |
| `AGENT_RESTOCK_MAX_ITEMS_PER_ORDER` | `50` | máximo de productos por orden |
| `LOCALAGENT_DB` | `localagent.db` | archivo SQLite |
| `AGENT_LOCAL_POWER_WATTS` | `0` | potencia del equipo mientras responde el modelo, para estimar la electricidad |
| `AGENT_ELECTRICITY_PER_KWH` | `0` | tarifa eléctrica por kWh |
| `AGENT_CLOUD_INPUT_PER_MILLION` | `0` | precio por millón de tokens de entrada del servicio con el que quieres comparar |
| `AGENT_CLOUD_OUTPUT_PER_MILLION` | `0` | ídem, de salida |
| `AGENT_PRICING_CURRENCY` | `USD` | moneda de esas tarifas |
| `SERVER_ADDRESS` | `127.0.0.1` | interfaz de red; ver [seguridad](#limitaciones-conocidas) |
| `SERVER_PORT` | `8080` | puerto |
| `SWAGGER_ENABLED` | `true` | documentación interactiva en `/swagger-ui/index.html` |

Los valores inválidos (por ejemplo un máximo negativo) hacen que la aplicación falle al arrancar con un mensaje claro.

**Costo estimado:** viene apagado (las cinco tarifas valen cero). No hay precios de ningún servicio en el código porque
cambian; los pones tú. Con tarifas, la respuesta incluye `cost` y la página lo muestra siempre como estimación.

## Interfaz web

Una sola página sin recursos externos (sin fuentes ni CDN): `index.html`, `app.css` y `app.js`. Sigue el recorrido de una
consulta como un registro de vuelo: pregunta → decisión del modelo → datos reales → efecto → respuesta.

- El indicador de red es un cable: continuo con red y **cortado** cuando se apaga el Wi-Fi.
- Tras cada pregunta, las filas del inventario que tocó una herramienta quedan marcadas (`○ CONSULTADO`, `■ EN ORDEN`)
  y la orden creada lleva el sello `NUEVA`.
- **Línea de tiempo** de cada consulta: una cascada que reparte el tiempo entre el modelo (decide, lee, redacta) y las
  herramientas, que duran milisegundos. Sale de `toolCalls` en la respuesta de la API.
- **Tres tareas, un solo resultado.** Pestañas **Preguntar / Leer boleta / Crear imagen** (con las flechas del teclado) y un
  único lugar para el resultado, con el mismo formato en las tres: lo que pediste, la barra de tiempo (modelo y servidor), los pasos
  del registro y el consumo de tokens con el total de la sesión. Mientras una tarea usa el modelo, las otras quedan bloqueadas.
- **Crear imagen**: describes un dibujo y Gemma lo hace en SVG, con espera de 1 a 2 minutos que se puede
  cancelar; se muestra dentro de un `img` y se puede descargar como SVG.
- **Hablar**: grabas la pregunta, Gemma la transcribe y el texto queda en la caja para que lo revises antes de preguntar.
- **Leer boleta**: pegas el texto de una boleta y la tabla muestra lo leído, si cuadra con el total y
  qué producto del inventario es cada línea.
- **Consumo** de cada consulta: tokens de entrada y de salida medidos por el modelo (con las vueltas de herramientas
  incluidas), el acumulado desde que abriste la página y, si configuraste tarifas, el costo estimado.
- **Barras de stock** bajo cada producto: stock actual, mínimo y, punteado, lo pendiente en la última orden (las órdenes
  no cambian el stock, por eso se dibuja aparte).
- Dos temas (claro y oscuro), teclado completo, lectores de pantalla y `prefers-reduced-motion`.

Para la charla hay dos diapositivas independientes en [`docs/diapositivas.html`](docs/diapositivas.html): el diagrama
"todo en tu laptop" y la comparación de modelos. Es un solo archivo sin recursos externos; se abre con doble clic.

## API

Documentación interactiva: http://localhost:8080/swagger-ui/index.html

| Método y ruta | Descripción |
|---|---|
| `POST /api/agent/query` | pregunta libre; el modelo decide las herramientas (`message`, `model`, `thinking` opcionales) |
| `POST /api/agent/query/stream` | igual, pero como flujo SSE: `progress` (el modelo empezó / terminó una herramienta), y al final `result` o `error` |
| `POST /api/images/jobs`, `GET`/`DELETE /api/images/jobs/{id}` | dibujo en segundo plano: 202 con el id, estado `RUNNING`/`DONE`/`FAILED`/`CANCELLED`, y dejar de esperar |
| `POST /api/agent/actions/restock` | igual, pero exige que se haya creado una orden |
| `GET /api/agent/status` | si el modelo está disponible |
| `POST /api/agent/evaluate` | compara herramientas esperadas y reales y la latencia por modelo; `runs` (1 a 5) repite cada caso para medir con qué frecuencia falla |
| `GET /api/agent/evaluate/cases` | casos de evaluación por defecto |
| `POST /api/receipts/read` | lee el texto de una boleta con el modelo y lo verifica (ver abajo); solo lee, no registra ventas |
| `POST /api/voice/transcribe` | transcribe un audio WAV con el modelo (ver abajo); solo transcribe, no ejecuta lo que se dice |
| `POST /api/images/create` | Gemma dibuja en SVG lo que se describe (ver abajo); el servidor reconstruye el dibujo con piezas permitidas |
| `GET /api/products?page=&size=` | inventario paginado (máximo 100 por página) |
| `GET /api/products/low-stock` | productos con stock crítico |
| `GET /api/products/{id}` | un producto |
| `GET /api/sales/summary?date=` | resumen de ventas de un día |
| `GET /api/restock-orders?page=&size=` | órdenes de reposición paginadas |

```bash
curl -X POST localhost:8080/api/agent/query -H "Content-Type: application/json" \
  -d '{"message":"¿Cuántas unidades quedan del Teclado Logitech?"}'
```

> En Git Bash de Windows los acentos en un JSON escrito en la línea de comandos pueden dar 400: envía el JSON desde un
> archivo UTF-8 con `--data-binary @archivo.json`.

### Leer una boleta

`POST /api/receipts/read` con `{"text": "…", "model": "gemma4:e2b"}` (el modelo es opcional; el texto, hasta 4.000
caracteres). El modelo extrae productos, cantidades y precios; **el servidor no se fía de lo que lee**: recalcula los
importes, compara la suma de las líneas con el total que dice la boleta, y busca cada línea en el inventario. `warnings` dice
qué no cuadra (suma distinta del total, línea repetida, producto desconocido, dato que el modelo no informó).

La respuesta también trae el consumo y los pasos del servidor, con la misma forma que una consulta: `tokens` (`prompt`, `completion`,
`total`, medidos por el modelo; `null` si no los informó), `cost` (solo con tarifas configuradas; siempre estimado) y `stages`, por
ejemplo `[{"name":"Modelo","ms":9300},{"name":"Verificar","ms":12}]`, medidos con reloj y que suman `executionTimeMs`.

Un total que no cuadra no siempre es un error de lectura: la boleta puede traer IGV, descuento o delivery que no son
líneas de producto, y el aviso lo dice. Solo lee: no registra ventas ni cambia el stock.

Medido con `gemma4:e2b` en 6 boletas de formatos distintos (18 lecturas): 15 de 18 exactas y 7–17 s por lectura. Los fallos
son siempre los mismos y estables: una boleta escrita tipo OCR (`tecl. logitech 3u`, que a veces se lee con cantidad 1) y
una de una sola línea que el modelo duplica. Cambiar las reglas del prompt solo cambia cuál de las dos falla. Son boletas
inventadas, así que no es una tasa de acierto para boletas reales.

### Preguntar con la voz

`POST /api/voice/transcribe` con un archivo **WAV** como cuerpo (`Content-Type: audio/wav`, hasta 2 MB: más de un minuto a 16 kHz
mono) y, si quieres, `?model=gemma4:e2b`. Devuelve `{"text": "…", "model": "…", "executionTimeMs": …}`. Gemma transcribe en tu
equipo; **solo transcribe**: no ejecuta lo que se dice en el audio. Un modelo pequeño puede oír mal una palabra, así que la página
deja el texto en la caja de pregunta para que lo revises antes de enviarlo.

El servidor valida el audio antes de tocar al modelo: vacío (422), sin cabecera WAV (422) y mayor de 2 MB o sin `Content-Length`
(413 `PAYLOAD_TOO_LARGE`, antes de leer el cuerpo, para que un archivo enorme no llene la memoria).

En la página, el botón **Hablar** graba con el micrófono del navegador y lo convierte a WAV de 16 kHz mono ahí mismo. No usa el
reconocimiento de voz del navegador (en Chrome suele enviar el audio a servidores de Google). La grabación se corta sola a los
30 s y el micrófono se libera al terminar. Necesita abrir la página desde `http://localhost:8080`.

Medido con la voz sintética de Windows (sin internet): «Cuántas unidades quedan del teclado Logitech» y su versión en inglés se
transcribieron exactos con `gemma4:e2b`, en 3–9 s. **No está medido con un micrófono real, ruido ni acentos.**

### Crear una imagen

`POST /api/images/create` con `{"prompt": "un paisaje de montañas andinas", "model": "gemma4:e2b"}` (el modelo es opcional; la
descripción, de 1 a 300 caracteres). Devuelve `{"svg": "…", "model": "…", "removed": 0, "executionTimeMs": …, "tokens": {…}, "cost": null, "stages": […]}`; `stages` son
`Modelo` y `Reconstruir SVG` con lo que tardó cada uno.

**Qué es y qué no:** Gemma dibuja en **SVG** (código de dibujo vectorial): formas simples y reconocibles, no fotos. Generar imágenes
de verdad con Ollama no es viable aquí: su generación de imágenes nació experimental solo en macOS (enero de 2026), pide modelos de
varios GB y este equipo tiene unos 6 GB libres y ninguna GPU que funcione.

**Seguridad:** un SVG puede llevar scripts, manejadores de eventos, estilos y recursos externos, y lo que escribe un modelo no es de
fiar. El servidor **no devuelve lo que escribió el modelo**: lo reconstruye solo con elementos y atributos de una lista blanca
(formas, texto y degradados), sin DOCTYPE ni entidades, con valores sin `url()` externas ni `javascript:`, y con límites de
profundidad, de elementos y de tamaño. `removed` dice cuántas piezas se descartaron. Muestra el SVG siempre dentro de una etiqueta
`img` (como hace la página), nunca insertado como HTML.

**Tiempo:** a unos 12 tokens por segundo en CPU, un dibujo tarda **de 35 s a 2 minutos** (44–54 s los medidos con el modelo libre)
y el tope de 1.800 tokens acota el peor caso a unos dos minutos y medio. Cancelar en la página deja de esperar, pero el modelo
sigue dibujando en el servidor y estará ocupado hasta que termine.

**Tema y estilo:** las instrucciones piden un dibujo plano con la **paleta de la aplicación** (crema, tinta, bermellón, verde azulado
y ámbar), con una excepción para paisajes y cielos (sin ella, el paisaje salía casi negro). Los tres ejemplos del panel son del tema
de la charla y de la tienda: los Andes de Ayacucho con una laptop, un estante de inventario con una caja casi vacía y una laptop con
candado y Wi-Fi tachado (IA sin internet). Medido con las mismas tres descripciones antes y después: 54-65 s y 731-770 tokens con la
paleta frente a 58-87 s y 744-831 sin ella, así que no cuesta latencia. Es una corrida por caso: el modelo varía de una vez a otra, y
la laptop sin Wi-Fi sale abstracta (la paleta se ve; el candado, poco).

**Calidad medida** con `gemma4:e2b` en 4 descripciones (antes de añadir la paleta): el paisaje andino y el gráfico de barras salen bien, un teclado
aceptable, y un logo con texto sale flojo (texto pisado sobre las formas). Es una muestra pequeña.

### Reposición hasta un objetivo

El modelo no hace cuentas: indica por producto el **stock objetivo** y el servidor calcula `objetivo − stock actual`.
Los productos que ya alcanzan el objetivo se omiten y se listan en `skipped`; si ninguno necesita reposición no se crea
ninguna orden y la respuesta lo explica. Con datos de ejemplo, "repón hasta 20" da 17, 18 y 16 unidades.

## Códigos de error

Todas las respuestas de error tienen la forma `{"success": false, "error": "CÓDIGO", "message": "…"}` (con `details`
en errores de validación). Los mensajes nunca incluyen texto interno del servidor ni del proveedor del modelo.

| Código | HTTP | Cuándo |
|---|---|---|
| `VALIDATION_ERROR` | 400 | campos que no cumplen las reglas (`details` indica cuáles) |
| `MALFORMED_REQUEST` | 400 | JSON inválido o con tipos incorrectos |
| `MISSING_PARAMETER`, `INVALID_PARAMETER` | 400 | parámetros de ruta o consulta |
| `UNSUPPORTED_MEDIA_TYPE` | 415 | cuerpo que no es JSON |
| `PRODUCT_NOT_FOUND` | 404 | el producto no existe |
| `BUSINESS_RULE_VIOLATION` | 422 | regla de negocio (cantidad inválida, límite de la orden, nada que reponer…) |
| `MODEL_NOT_ALLOWED` | 422 | modelo fuera de `AGENT_ALLOWED_MODELS` |
| `MODEL_BUSY` | 429 | el modelo ya atiende otra consulta (`Retry-After`) |
| `MODEL_UNAVAILABLE` | 503 | Ollama apagado o modelo sin descargar |
| `AGENT_EXECUTION_ERROR` | 500 | fallo del agente al ejecutar |
| `PAYLOAD_TOO_LARGE` | 413 | el audio supera 2 MB o la petición no declara su tamaño |
| `NOT_FOUND`, `METHOD_NOT_ALLOWED`, `HTTP_ERROR`, `INTERNAL_ERROR` | 404 / 405 / varios / 500 | ruteo y fallos no previstos |

## Arquitectura

MVC organizado por funcionalidad: cada tema (`inventory`, `sales`, `restock`, `agent`, `receipt`, `voice`, `image`, `common`)
tiene las mismas carpetas, y el modelo de IA es una pieza intercambiable.

```
<funcionalidad>/
  controller   controladores REST y sus DTOs (la "C" de MVC; la "V" es la página en resources/static)
  service      casos de uso, reglas e interfaces hacia afuera (sin Spring ni JPA)
  model        datos y reglas del negocio (sin frameworks)
  repository   JPA sobre SQLite
  ai           cliente de Ollama con Spring AI
  tools        herramientas @Tool que el modelo puede invocar
config         ensamblado de beans y propiedades tipadas
```

Flujo: `@Tool` o controlador → servicio → interfaz → `repository` o `ai`. Los servicios no importan Spring, JPA ni
las demás carpetas, así que se prueban con un modelo falso; las herramientas y controladores nunca tocan JPA. Las reglas
están comprobadas por `ArchitectureRulesTest`.

Detalles que importan:

- **Dos llamadas por consulta:** primero el modelo con herramientas y sin formato; después, solo si hizo falta, una
  llamada sin herramientas que clasifica la intención. Pedir JSON en el mismo prompt que las herramientas hace que el
  modelo responda directo sin llamarlas.
- **`thinking`:** desactivado por defecto porque multiplica la latencia (de ~40 s a ~116 s en CPU con `gemma4:e4b`).
- **Esquema con Flyway:** `V1__create_schema.sql` es idempotente; Hibernate solo valida (`ddl-auto: validate`).
- **Concurrencia:** `ModelGate` deja pasar una consulta al modelo cada vez; las demás reciben 429 en lugar de acumularse.

## Pruebas

```bash
mvn test                              # backend: dominio, casos de uso, HTTP, persistencia, arquitectura, E2E
node --test src/test/js/app.test.mjs  # interfaz: el app.js real contra un DOM mínimo, sin dependencias
```

El modelo se simula en las pruebas, así que no necesitan Ollama. Para medir el modelo real usa
`POST /api/agent/evaluate`.

## Rendimiento esperado

Medido en un portátil con CPU (la GPU de este equipo falla con CUDA), con la base de ejemplo:

Mediciones con el modelo repartido 75 % CPU / 25 % GPU (lo que hacía Ollama 0.40 con solo `CUDA_VISIBLE_DEVICES=-1`):

| Situación | `gemma4:e2b` | `gemma4:e4b` |
|---|---|---|
| Primera consulta tras arrancar (carga en frío del modelo) | 30–70 s | 40–65 s |
| Consulta con una herramienta (modelo caliente) | 3,5–4,5 s | 4–8 s |
| Stock crítico + orden de reposición (modelo caliente) | 5–10 s | 13–16 s |
| Endpoints sin modelo | milisegundos | milisegundos |

En **CPU pura** (`100% CPU`) las tres preguntas de la demo tardan unos 5 s, 6 s y 17 s con `gemma4:e2b`: el reparto con la GPU
casi duplica la velocidad de la consulta que escribe, pero el equipo la tuvo caída por CUDA, así que para una demostración
es preferible el modo seguro.

Cifras de cinco rondas de tres preguntas con `gemma4:e2b` (15 de 15 correctas, cantidades 17/18/16 exactas) y de la
evaluación de seis casos con ambos modelos. Los tiempos son los mismos con y sin internet. En la evaluación de 6 casos (incluye trampas) ambos aciertan 5/6.
Calienta el modelo con una pregunta antes de una demostración.

## Limitaciones conocidas

- **Sin autenticación.** Escucha solo en `127.0.0.1`. Para exponerla en red hay que añadir antes Spring Security.
- **Cancelar desde el navegador no detiene al modelo:** la interfaz deja de esperar, pero Ollama termina la generación.
- **Las órdenes no modifican el stock:** registran el pedido; por eso los productos siguen marcados como bajos.
- **Un modelo pequeño se equivoca a veces.** En "Repón hasta 2 unidades" intenta crear una orden aunque no haga falta;
  el servidor la rechaza y no se guarda nada, pero la evaluación lo cuenta como herramienta innecesaria.
- **Latencia en CPU:** la primera consulta tras reiniciar tarda de más y el arranque en frío del backend puede pasar
  del minuto.
- **Rutas mal formadas** (por ejemplo con `%` inválido) pueden recibir un 400 en HTML de Tomcat, anterior a la aplicación.
- **`/api/products/low-stock` no está paginado.**
- **Imágenes:** son dibujos vectoriales simples, no fotos, y tardan de 1 a 2 minutos. El texto dentro del dibujo suele salir mal.
- **Voz:** solo se probó con voz sintética. La página necesita permiso de micrófono y que se abra desde `localhost`; en el navegador
  integrado de algunas herramientas el micrófono está bloqueado.
- **Leer boletas:** un modelo pequeño puede leer mal un número o duplicar una línea; por eso el servidor verifica y avisa. Solo
  se comparan con las primeras 100 filas del inventario.
- **Ollama se actualiza solo** y reinicia su servidor sin la variable de CPU.

## Quitar fondo de una foto (local, CPU)

La pestaña **Quitar fondo** acepta PNG y JPEG de hasta 6 MB y 12 megapíxeles. Compara original y resultado y permite descargar un PNG transparente. Usa **U2NETP con ONNX Runtime**, un modelo de segmentación especializado, independiente de Gemma. Es una operación directa del panel: no es una herramienta elegida por el agente de inventario. No registra ventas ni modifica stock.

Preparación, **una sola vez con internet**, desde la raíz del repositorio (Python 3.11 o superior):

```powershell
python -m venv .venv-background
.venv-background\Scripts\python.exe -m pip install -r scripts/requirements-background.txt
.venv-background\Scripts\python.exe scripts/prepare_background.py
$env:BACKGROUND_PYTHON = "$PWD\.venv-background\Scripts\python.exe"
$env:OLLAMA_MODEL = "gemma4:e2b"
java -jar target/local-agent-0.1.0.jar
```

En macOS/Linux usa `.venv-background/bin/python` y `export BACKGROUND_PYTHON="$PWD/.venv-background/bin/python"`. Arranca desde la raíz del repo o configura `BACKGROUND_WORKER` y `BACKGROUND_MODEL` con rutas absolutas. El archivo del modelo está excluido de Git; cada instalación debe prepararlo. El descargador comprueba la suma publicada antes de guardarlo. La aplicación **nunca descarga modelos durante una petición** ni utiliza APIs cloud para el recorte.

API: `POST /api/images/remove-background` con el archivo como cuerpo y `Content-Type: image/png` o `image/jpeg`, con `Content-Length`. Devuelve `pngBase64`, `model` y `executionTimeMs`. Si faltan Python, las dependencias o el modelo, devuelve 503 con instrucciones; los archivos demasiado grandes reciben 413. El proceso tiene un máximo de 60 s, usa CPU y comparte el turno de procesamiento con las otras tareas para no saturar la laptop. Las fotos temporales se eliminan al terminar; el resultado solo se devuelve al navegador.

El modelo pequeño prioriza el uso local con poca memoria; cabello, cristales, sombras y fondos complejos pueden necesitar retoques. Ensaya con tus propias fotos antes de la charla. El runtime necesita Python además de Java: lleva el entorno instalado, el modelo y los scripts, junto con el JAR.

### Estilos de dibujo

**Crear imagen** incorpora Ilustración, Icono y Diagrama. Las instrucciones refuerzan márgenes, proporciones, jerarquía visual y texto breve. La API acepta `style: "ILLUSTRATION"`, `"ICON"` o `"DIAGRAM"` en `/api/images/create` y `/api/images/jobs`; omitirlo mantiene el estilo de ilustración. La galería solo se reutiliza para Ilustración; los demás estilos se generan con el modelo. Son mejoras de instrucciones, no un generador de fotografías ni una garantía de calidad en cada generación.

Referencias: [U²-Net y licencia del modelo](https://github.com/xuebinqin/U-2-Net), [distribución ONNX de U2NETP y suma publicada](https://github.com/danielgatis/rembg/blob/main/rembg/sessions/u2netp.py). El preprocesamiento emplea RGB 320×320, normalización ImageNet y reescala la máscara a la resolución original. El PNG conserva la orientación EXIF y combina la transparencia original con la máscara; no conserva metadatos de la foto.

## Licencia

MIT. Ver [LICENSE](LICENSE).
