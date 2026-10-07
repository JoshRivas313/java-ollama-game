package com.localagent.adapter.out.ai;

import com.localagent.application.dto.AgentIntent;
import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.ModelReply;
import com.localagent.application.dto.ModelStatus;
import com.localagent.application.exception.AgentExecutionException;
import com.localagent.application.exception.ModelUnavailableException;
import com.localagent.application.port.out.AiModelPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;

/** Adaptador de salida: habla con Gemma (vía Ollama) usando el ChatClient de Spring AI. */
@Component
public class SpringAiChatClientAdapter implements AiModelPort {

    private static final Logger log = LoggerFactory.getLogger(SpringAiChatClientAdapter.class);

    private static final String SYSTEM_PROMPT = """
            Eres un asistente de inventario y ventas. Hoy es %s.
            Reglas:
            - Para obtener datos usa SIEMPRE las herramientas; nunca inventes productos, stock ni ventas.
            - Usa una herramienta solo si hace falta para responder. Si la pregunta no trata de inventario
              o ventas, no uses ninguna herramienta y dilo con amabilidad.
            - Para reponer "hasta N unidades", llama a createRestockOrder con N como stock objetivo de cada producto
              (targetStock); el servidor calcula cuántas unidades pedir, no hagas cuentas tú.
            - Si createRestockOrder dice que un producto ya alcanza el objetivo, no lo incluyas y vuelve a pedir la orden
              con los demás; si ninguno necesita reposición, díselo al usuario y no crees la orden.
            - Si getProductByName devuelve varios productos, menciónalos todos con su stock; no elijas uno por tu cuenta.
            - Solo crea órdenes de reposición cuando el usuario lo pida explícitamente.
            - Si una herramienta devuelve un error, explícalo con claridad al usuario. Nunca digas que una orden se
              creó si la herramienta respondió con un error: si no volviste a pedirla con éxito, di que no se creó nada.
            - Primero llama a las herramientas que necesites; solo cuando tengas sus resultados, escribe la respuesta final.
            - Responde en español y de forma breve.
            """;

    private static final String CLASSIFY_PROMPT = """
            Clasifica la petición del usuario y devuelve SOLO el JSON pedido.
            - QUERY: pide consultar datos de inventario o de ventas.
            - ACTION: pide crear o modificar algo (por ejemplo una orden de reposición).
            - OUT_OF_SCOPE: no trata de inventario ni de ventas (saludos, cultura general, etc.).
            """;

    /** Forma de la respuesta de clasificación; Ollama la aplica con el esquema JSON nativo. */
    record IntentClassification(AgentIntent intent) {
    }

    private final BeanOutputConverter<IntentClassification> converter = new BeanOutputConverter<>(IntentClassification.class);
    private final ChatClient chatClient;
    private final ChatClient structuringClient;
    private final Clock clock;
    private final String baseUrl;
    private final String defaultModel;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();

    public SpringAiChatClientAdapter(@Qualifier("toolChatClient") ChatClient chatClient,
                                     @Qualifier("structuringChatClient") ChatClient structuringClient, Clock clock,
                                     @Value("${spring.ai.ollama.base-url}") String baseUrl,
                                     @Value("${spring.ai.ollama.chat.options.model}") String defaultModel) {
        this.chatClient = chatClient;
        this.structuringClient = structuringClient;
        this.clock = clock;
        this.baseUrl = baseUrl;
        this.defaultModel = defaultModel;
    }

    @Override
    public ModelReply ask(String message, AgentOptions options) {
        String model = resolveModel(options);
        OllamaChatOptions.Builder chatOptions = OllamaChatOptions.builder().model(model);
        // Sin thinking solicitado se desactiva de forma explícita: si no, Ollama razona por defecto y cada
        // llamada genera cientos de tokens ocultos (en CPU, unos 9 tokens/s) que dominan la latencia.
        if (options.thinking()) {
            chatOptions.enableThinking();
        } else {
            chatOptions.disableThinking();
        }
        try {
            ChatResponse response = chatClient.prompt()
                    .system(SYSTEM_PROMPT.formatted(LocalDate.now(clock)))
                    .user(message)
                    .options(chatOptions.build())
                    .call()
                    .chatResponse();
            return toReply(response, model, options.thinking());
        } catch (RuntimeException e) {
            if (isConnectionProblem(e)) {
                throw new ModelUnavailableException(
                        "No se pudo conectar con Ollama en " + baseUrl + ". ¿Está corriendo y con el modelo '"
                                + model + "' descargado?", e);
            }
            if (isModelMissing(e)) {
                throw new ModelUnavailableException("El modelo '" + model + "' no está descargado en Ollama. "
                        + "Descárgalo con: ollama pull " + model, e);
            }
            // El detalle del proveedor queda en la causa (se registra en el log), no en el mensaje que ve el cliente.
            throw new AgentExecutionException("Error al ejecutar el modelo '" + model + "'", e);
        }
    }

    private ModelReply toReply(ChatResponse response, String model, boolean thinkingRequested) {
        String text = response == null || response.getResult() == null ? null
                : response.getResult().getOutput().getText();
        String thinking = null;
        if (thinkingRequested && response != null && response.getResult() != null) {
            Object t = response.getResult().getMetadata().get("thinking");
            thinking = t == null || t.toString().isBlank() ? null : t.toString();
        }
        return new ModelReply(text == null ? "" : text.strip(), thinking, model);
    }

    /**
     * Clasifica la petición con una llamada sin tools y con el esquema JSON nativo de Ollama. Solo se usa cuando el
     * modelo no invocó herramientas: si las usó, la intención se deduce de lo ocurrido y esta llamada se ahorra.
     * Un fallo aquí nunca rompe la consulta: devuelve null y el usuario ve igual la respuesta del modelo.
     */
    @Override
    public AgentIntent classify(String question, String answer, AgentOptions options) {
        String model = resolveModel(options);
        try {
            String json = structuringClient.prompt()
                    .system(CLASSIFY_PROMPT)
                    .user("Petición del usuario:\n" + question)
                    .options(OllamaChatOptions.builder().model(model).format(converter.getJsonSchemaMap())
                            .disableThinking().build())
                    .call()
                    .content();
            IntentClassification result = converter.convert(json);
            return result == null ? null : result.intent();
        } catch (RuntimeException e) {
            log.warn("No se pudo clasificar la petición con '{}' ({})", model, e.getMessage());
            return null;
        }
    }

    private String resolveModel(AgentOptions options) {
        return options.model() == null || options.model().isBlank() ? defaultModel : options.model();
    }

    @Override
    public ModelStatus status() {
        try {
            HttpResponse<String> response = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/tags")).timeout(Duration.ofSeconds(3)).GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                return new ModelStatus(false, defaultModel, "ollama", "Ollama respondió HTTP " + response.statusCode());
            }
            boolean installed = response.body().contains("\"" + defaultModel + "\"")
                    || response.body().contains("\"" + defaultModel + ":");
            return installed
                    ? new ModelStatus(true, defaultModel, "ollama", "Modelo disponible localmente")
                    : new ModelStatus(false, defaultModel, "ollama", "Ollama está activo pero el modelo '"
                    + defaultModel + "' no está descargado (ollama pull " + defaultModel + ")");
        } catch (IOException e) {
            return new ModelStatus(false, defaultModel, "ollama", "Ollama no responde en " + baseUrl);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new ModelStatus(false, defaultModel, "ollama", "Comprobación interrumpida");
        }
    }

    /** Ollama responde 404 con {"error":"model 'x' not found"} cuando el modelo no está descargado. */
    private static boolean isModelMissing(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            String m = c.getMessage();
            if (m != null && m.contains("404") && m.toLowerCase().contains("not found")) {
                return true;
            }
        }
        return false;
    }

    private static boolean isConnectionProblem(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c instanceof java.net.ConnectException || c instanceof java.net.UnknownHostException
                    || c instanceof org.springframework.web.client.ResourceAccessException) {
                return true;
            }
        }
        return false;
    }
}
