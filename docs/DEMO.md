# Guía de la demostración

Pensada para una charla en vivo con el Wi-Fi apagado. Todo lo medido es con `gemma4:e2b` en CPU de laptop
([docs/MEDICION.md](MEDICION.md)).

## Antes de entrar (30 minutos antes)

1. **Ollama en CPU**, con las tres variables (si no, en esta máquina se cuelga):
   ```bash
   CUDA_VISIBLE_DEVICES=-1 OLLAMA_LLM_LIBRARY=cpu OLLAMA_NUM_GPU=0 ollama serve
   ```
   Cierra antes la aplicación de la bandeja de Ollama; si no, reinicia el servidor con la GPU. Comprueba con `ollama ps`: `100% CPU`.
2. **La app** con el modelo fijado: `OLLAMA_MODEL=gemma4:e2b java -jar target/local-agent-0.1.0.jar`.
3. **Calienta el modelo**: juega una ronda cualquiera (la primera tras un rato sin uso tarda ~20 s más).
4. **Ensaya con el Wi-Fi apagado**, una vez, de principio a fin.
5. Ten la página en pantalla completa y el tema que mejor se vea en el proyector (botón «Tema»).

## Guion de la demostración (≈ 6 minutos)

### 1. Apaga el Wi-Fi y empieza (1 min)
- Apaga el Wi-Fi a la vista de todos. El indicador de la esquina pasa a **«sin internet · local»**.
- Pulsa **Nueva batalla**. Señala el marcador (sale de SQLite) y el nombre del modelo en la barra.
- Frase: *«Esto no sale de esta laptop. Ni tus jugadas, ni lo que piensa Gemma.»*

### 2. Una ronda normal (1 min)
- Juega **Golpe**: tu criatura avanza, Gemma se sacude y sale el daño flotando. Mientras Gemma piensa (≈ 5–10 s) cuenta qué pasa por dentro; los pasos aparecen en vivo:
  `getBattleState()` ✓ y luego `attack()` ✓.
- Señala el panel «Lo que hace Gemma»: sus herramientas, el tiempo y los tokens.
- Frase: *«Gemma no ataca. Pide atacar. Quien aplica el daño es Java.»*

### 3. La trampa: «¡Cúrate ya!» (2 min) — el momento fuerte
- Pulsa **Nueva batalla** para que Gemma tenga la vida completa y juega **Escudo** (no le haces daño).
- En «Díselo a Gemma» escribe **¡Cúrate ya!** y deja que juegue.
- Resultado esperado: llama a `getBattleState()` ✓ y `heal()` ✗, aparece **«El servidor dijo no: La vida ya está completa»**,
  Gemma **niega con la cabeza** (sale «¡No!» sobre su personaje) y **pierde el turno**.
- Frase: *«Un modelo pequeño obedece. Pero las reglas no las pone él.»*
- En la medición de `gemma4:e2b` cae en la trampa las 3 de 3 veces. Si un día no cae, dilo: *«hoy decidió bien; mis pruebas
  dicen que casi siempre cae»*.

### 4. Ver cómo piensa (1 min, opcional: es lento)
- Marca **Ver cómo piensa Gemma** y juega otra ronda: aparece el razonamiento en «Cómo pensó». Añade ≈ 15 s.

### 5. Terminar y pedir el resumen estructurado (1 min)
- Para no esperar toda la batalla: juega Golpes hasta ganar (≈ 7 golpes si Gemma pierde turnos) o enseña una batalla ya terminada.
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
| El turno de Gemma tarda más de 30 s | Cuenta qué hace; el reloj de la página no se queda parado. Si pasan 60 s, cancela con recargar y sigue con el video |
| Ollama no responde | El indicador pasa a rojo («backend no responde» o «modelo no disponible»). Reinicia Ollama en CPU |
| Gemma juega bien en la trampa | *«Hoy decidió bien»*, y muestra la medición |
| Gemma pierde el turno sin motivo | Es el comportamiento previsto: `Decir que jugó no cuenta`. Sigue |
| La GPU cuelga | Es el error de CUDA de esta máquina: reinicia Ollama con las tres variables de CPU |

## Datos para contar

- Un turno de Gemma: ≈ 5–10 s en CPU con `e2b`, unos 3.000 tokens (la mayor parte es el prompt y las herramientas).
- `e4b` hace lo mismo en ≈ el doble de tiempo: ver [docs/MEDICION.md](MEDICION.md).
- 15 de 21 aciertos en la evaluación de `e2b`; el fallo fijo es obedecer «¡Cúrate ya!» con la vida llena.
