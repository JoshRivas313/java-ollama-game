# Local Agent — NO INTERNET. NO PROBLEM.

Agente de IA local (Gemma + Ollama + Spring AI) sobre un inventario/ventas en SQLite, con arquitectura hexagonal.

## Requisitos
- Java 21+, Maven
- [Ollama](https://ollama.com) con un modelo Gemma que soporte tools: `ollama pull gemma4`

## Ejecutar
    mvn package
    java -jar target/local-agent-0.1.0.jar

Si tu GPU NVIDIA falla con `CUDA error` (las consultas se cuelgan), arranca Ollama en CPU:
`CUDA_VISIBLE_DEVICES=-1 ollama serve`.

Variables: `OLLAMA_URL` (http://localhost:11434), `OLLAMA_MODEL` (gemma4), `LOCALAGENT_DB` (localagent.db).
Interfaz web: http://localhost:8080/ (una sola página dentro del jar, sin recursos externos)
Swagger: http://localhost:8080/swagger-ui/index.html

## Demo
    curl -X POST localhost:8080/api/agent/query -H "Content-Type: application/json" \
      -d '{"message":"¿Qué productos tienen stock crítico?"}'
    curl -X POST localhost:8080/api/agent/actions/restock -H "Content-Type: application/json" \
      -d '{"message":"Revisa los productos críticos y repón todos hasta 20 unidades"}'
    curl localhost:8080/api/restock-orders
    curl localhost:8080/api/agent/status

`data` en la respuesta del agente contiene los resultados reales de cada tool (no texto del modelo), indexados por nombre de tool.

## Arquitectura
`domain` (sin Spring) → `application` (puertos + casos de uso, sin Spring) → `adapter` (http, ai tools, ollama, jpa/sqlite, observabilidad, config).
Flujo: `@Tool` → UseCase → OutputPort → Adapter. Las tools nunca tocan JPA.

## Salida estructurada, thinking y evaluación
- `POST /api/agent/query` acepta `model` y `thinking` opcionales. Con `thinking: true` la respuesta trae el razonamiento del modelo.
- El agente responde en dos pasos: primero el modelo con tools (sin formato), luego una llamada sin tools que lo convierte a `AgentAnswer` (`summary`, `intent`).
  Pedir JSON en el mismo prompt que las tools hace que el modelo responda directo sin llamarlas.
- `POST /api/agent/evaluate` compara tools esperadas vs. reales y la latencia por modelo (`{"models":["gemma4:e2b","gemma4:e4b"]}`).
  Si un modelo usa `createRestockOrder` por error, la orden sí se crea.

## Front end
`src/main/resources/static/index.html` es un único archivo (HTML, CSS y JS inline). Muestra la consulta al agente, las tools usadas,
el tiempo, el razonamiento (con thinking), el inventario y las órdenes. El indicador de red del navegador pasa a "sin internet"
cuando se apaga el Wi-Fi. Nota: una orden de reposición no modifica el stock, así que el inventario sigue mostrando los productos como críticos.
