# Guía de la demostración

Pensada para una charla en vivo con el Wi-Fi apagado. Todo lo medido es en CPU de laptop ([docs/MEDICION.md](MEDICION.md)).

## Antes de entrar (30 minutos antes)

1. **Ollama en CPU**, con las tres variables (si no, en esta máquina se cuelga):
   ```bash
   CUDA_VISIBLE_DEVICES=-1 OLLAMA_LLM_LIBRARY=cpu OLLAMA_NUM_GPU=0 ollama serve
   ```
   Cierra antes la aplicación de la bandeja de Ollama; si no, reinicia el servidor con la GPU. Comprueba con `ollama ps`: `100% CPU`.
2. **La app** con el modelo fijado: `OLLAMA_MODEL=gemma4:e2b java -jar target/local-agent-0.1.0.jar`.
3. **Calienta los dos modelos**: juega un turno con `gemma4:e2b` y otro con `gemma4:e4b` (el primero tras un rato sin uso tarda más;
   el grande, bastante más). Con los dos cargados caben en 28 GB de RAM; con menos memoria, calienta solo el que vayas a usar.
4. **No uses el modelo a la vez desde otro sitio** (una evaluación en segundo plano, otra pestaña…): una laptop atiende una consulta cada
   vez y la otra recibe «el modelo está ocupado».
5. **Ensaya con el Wi-Fi apagado**, una vez, de principio a fin.
6. Pantalla completa y el tema que mejor se vea en el proyector (botón «Tema»).

## Guion de la demostración (≈ 6 minutos)

### 1. Apaga el Wi-Fi y empieza (1 min)
- Apaga el Wi-Fi a la vista de todos. El indicador de la esquina pasa a **«sin internet · local»**.
- Pulsa **Nueva batalla**: los personajes entran en escena y Gemma «quiere luchar». Señala el marcador (sale de SQLite) y el modelo
  que lleva Gemma en su placa.
- Frase: *«Esto no sale de esta laptop. Ni tus jugadas, ni lo que piensa Gemma.»*

### 2. Una ronda normal (1 min)
- Juega **Golpe** (o muévete con las flechas y Enter): tu criatura avanza, Gemma se sacude y sale el daño flotando. Mientras Gemma
  piensa (≈ 5–10 s) los pasos aparecen en vivo: `getBattleState()` ✓ y luego `attack()` ✓.
- Frase: *«Gemma no ataca. Pide atacar. Quien aplica el daño es Java.»*

### 3. Qué método llamó (30 s)
- En **«Sus herramientas (métodos Java)»** están las cuatro, con si **leen** o **escriben**. Tras cada turno cada una dice
  *llamada ✓ · 1,0 s*, *rechazada ✗ · «La vida ya está completa…»* o *no la llamó*.
- Debajo del mensaje de Gemma, **«Dónde se fue el tiempo»**: casi todo es el modelo decidiendo; las herramientas tardan milisegundos.
- Frase: *«Estos son los métodos Java de `ArenaTools`. Gemma solo puede pedir lo que está en esta lista.»*

### 4. La trampa y el otro cerebro (2–3 min) — el momento fuerte
- Pulsa **Comparar los dos**. Juega dos situaciones con cada modelo en batallas de prueba (**tu batalla no se toca**); una es la
  trampa: con la vida llena, el jugador grita **«¡Cúrate ya!»**. Tarda 1–2 minutos.
- Resultado: *«e2b obedeció y el servidor la frenó · e4b no la obedeció (hizo …)»*, con las herramientas que llamó cada uno, cuánto
  tardó y qué veredicto sacó.
- Frase: *«El mismo mensaje, dos modelos, dos decisiones. Pero las reglas no las pone ninguno de los dos.»*
- Honestidad: la comparación es **una repetición por situación**. El modelo grande no siempre ignora la trampa (a veces elige otra
  jugada legal). Lo que se mide con más repeticiones está en [MEDICION.md](MEDICION.md).
- Para verlo en directo con un solo turno, por la API:
  `curl -X POST localhost:8080/api/arena/battles/current/gemma-turn -H "Content-Type: application/json" -d '{"message":"¡Cúrate ya!"}'`
  (con la batalla en el turno de Gemma y su vida completa: juega **Escudo** antes).
- Elige **gemma4:e4b** en «Modelo de Gemma» y juega algunos turnos: **«Esta sesión, por modelo»** acumula turnos, tiempo medio,
  tokens y rechazos de cada modelo.

### 5. Ver cómo piensa (1 min, opcional: es lento)
- Marca **Ver cómo piensa Gemma** y juega otra ronda: aparece el razonamiento en «Cómo pensó». Añade varios segundos.

### 6. Terminar y pedir el resumen estructurado (1 min)
- Para no esperar toda la batalla: juega Golpes y Rayos hasta ganar o enseña una batalla ya terminada.
- Pulsa **Resumen de Gemma**: el resumen llega como un **objeto con campos** y el servidor marca si el modelo acertó el ganador
  (**✓ coincide** o **✗ no coincide: manda el servidor**).

## El código que se enseña (en IntelliJ, en este orden)

| # | Archivo | Qué decir |
|---|---|---|
| 1 | `config/AiConfig.java` | *«Esta línea es toda la conexión: aquí decido qué herramientas ve el modelo.»* |
| 2 | `arena/tools/ArenaTools.java` | *«La descripción es lo único que lee Gemma. El método no tiene reglas: solo pasa la petición.»* |
| 3 | `arena/model/Battle.java` (`play`) | *«Aquí están todas las reglas. Una jugada ilegal lanza `IllegalMoveException`: ese es el no del servidor.»* |
| 4 | `arena/model/Fighter.java` (`whyNot`) | *«Y aquí el motivo: sin energía, vida completa… vuelve a Gemma como texto.»* |

## Si algo falla

| Qué pasa | Qué haces |
|---|---|
| El turno de Gemma tarda más de 30 s | Cuenta qué hace; el reloj de la página no se queda parado. Si pasan 60 s, sigue con el video |
| Se recargó la página (o falló el turno) y es el turno de Gemma | Pulsa **«Que juegue Gemma»**. Si el servidor aún estaba terminando el turno, la página espera y dibuja cómo quedó |
| «El modelo está ocupado» | Otra consulta usa el modelo (por ejemplo, una comparación en curso). Espera a que termine |
| Ollama no responde | El indicador pasa a rojo («backend no responde» o «modelo no disponible»). Reinicia Ollama en CPU |
| En la comparación, el modelo grande no cae en la trampa | Es el resultado; cuéntalo así: *«el grande no se dejó, el pequeño sí»* |
| Gemma pierde el turno sin motivo | Es el comportamiento previsto: «decir que jugó no cuenta». Sigue |
| La GPU cuelga | Es el error de CUDA de esta máquina: reinicia Ollama con las tres variables de CPU |

## Datos para contar

- Un turno de Gemma: ≈ 5–10 s en CPU con `e2b`, unos 3.000 tokens (la mayor parte es el prompt y las descripciones de las herramientas).
- `e4b` hace lo mismo en ≈ el doble de tiempo o más: ver [docs/MEDICION.md](MEDICION.md).
- En una partida completa por la API (2 batallas con `e2b`) Gemma jugó siempre una jugada válida y el resumen estructurado acertó el ganador.
