package com.localagent.adapter.out.ai;

import com.localagent.application.dto.AgentIntent;
import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.ModelReply;
import com.localagent.application.dto.TokenUsage;
import com.localagent.application.dto.ModelStatus;
import com.localagent.application.exception.AgentExecutionException;
import com.localagent.application.exception.ModelUnavailableException;
import com.localagent.application.port.out.AiModelPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Map;

/** Adaptador de salida: habla con Gemma (vía Ollama) usando el ChatClient de Spring AI. */
@Component
public class SpringAiChatClientAdapter implements AiModelPort {

    private static final Logger log = LoggerFactory.getLogger(SpringAiChatClientAdapter.class);

    // Los prompts viven en src/main/resources/prompts y se rellenan con parámetros ({today}, {question}): editarlos no
    // exige tocar código y el texto del usuario nunca se concatena dentro de la plantilla.
    private static final PromptTemplate SYSTEM_PROMPT = new PromptTemplate(new ClassPathResource("prompts/system.st"));
    private static final PromptTemplate CLASSIFY_SYSTEM = new PromptTemplate(new ClassPathResource("prompts/classify-system.st"));
    private static final PromptTemplate CLASSIFY_USER = new PromptTemplate(new ClassPathResource("prompts/classify-user.st"));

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
                    .system(SYSTEM_PROMPT.render(Map.of("today", LocalDate.now(clock).toString())))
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
        return new ModelReply(text == null ? "" : text.strip(), thinking, model, usageOf(response));
    }

    /**
     * Spring AI acumula el uso de todas las vueltas de herramientas en la respuesta final. Sin cifras (el modelo no las
     * informó) o con ceros, se devuelve null: mostrar "0 tokens" sería un dato falso.
     */
    private static TokenUsage usageOf(ChatResponse response) {
        if (response == null || response.getMetadata() == null || response.getMetadata().getUsage() == null) {
            return null;
        }
        Integer in = response.getMetadata().getUsage().getPromptTokens();
        Integer out = response.getMetadata().getUsage().getCompletionTokens();
        int prompt = in == null ? 0 : in, completion = out == null ? 0 : out;
        return prompt + completion == 0 ? null : new TokenUsage(prompt, completion);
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
                    .system(CLASSIFY_SYSTEM.render())
                    .user(CLASSIFY_USER.render(Map.of("question", question)))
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
