package com.localagent.receipt.ai;

import com.localagent.agent.ai.OllamaErrors;
import com.localagent.agent.ai.OllamaUsage;

import com.localagent.agent.service.AgentOptions;
import com.localagent.receipt.service.ReceiptExtraction;
import com.localagent.agent.service.AgentExecutionException;
import com.localagent.receipt.service.ReceiptExtractorPort;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Adaptador de salida que lee boletas con Gemma (vía Ollama). Usa el cliente SIN herramientas: leer un texto no necesita
 * (ni debe poder) tocar la base de datos. Ollama aplica el esquema JSON de forma nativa, así que la salida siempre tiene
 * la forma esperada; que los NÚMEROS sean correctos lo comprueba el servidor después, no el modelo.
 */
@Component
public class SpringAiReceiptExtractor implements ReceiptExtractorPort {

    private static final PromptTemplate SYSTEM = new PromptTemplate(new ClassPathResource("prompts/receipt-system.st"));

    /** Forma de lo que devuelve el modelo; los nombres en español son los que se ven en el esquema que recibe. */
    record Draft(List<DraftLine> items, Double total) {
    }

    record DraftLine(String descripcion, Double cantidad, Double precioUnitario) {
    }

    private final BeanOutputConverter<Draft> converter = new BeanOutputConverter<>(Draft.class);
    private final ChatClient client;
    private final String baseUrl;
    private final String defaultModel;

    public SpringAiReceiptExtractor(@Qualifier("structuringChatClient") ChatClient client,
                                    @Value("${spring.ai.ollama.base-url}") String baseUrl,
                                    @Value("${spring.ai.ollama.chat.options.model}") String defaultModel) {
        this.client = client;
        this.baseUrl = baseUrl;
        this.defaultModel = defaultModel;
    }

    @Override
    public ReceiptExtraction extract(String text, AgentOptions options) {
        String model = options.model() == null || options.model().isBlank() ? defaultModel : options.model();
        ChatResponse response;
        try {
            response = client.prompt()
                    .system(SYSTEM.render())
                    .user(text)   // el texto de la boleta va como mensaje del usuario, nunca dentro de la plantilla
                    .options(OllamaChatOptions.builder().model(model).format(converter.getJsonSchemaMap())
                            .disableThinking().build())
                    .call()
                    .chatResponse();
        } catch (RuntimeException e) {
            throw OllamaErrors.translate(e, model, baseUrl);
        }
        Draft draft;
        try {
            draft = converter.convert(OllamaUsage.textOf(response));
        } catch (RuntimeException e) {
            throw new AgentExecutionException("El modelo '" + model + "' no devolvió la boleta en el formato esperado", e);
        }
        if (draft == null) {
            throw new AgentExecutionException("El modelo '" + model + "' no devolvió ninguna lectura", null);
        }
        List<DraftLine> items = draft.items() == null ? List.of() : draft.items();
        return new ReceiptExtraction(items.stream()
                .map(i -> new ReceiptExtraction.Line(i.descripcion(), i.cantidad(), i.precioUnitario())).toList(),
                draft.total(), model, OllamaUsage.of(response));
    }
}
