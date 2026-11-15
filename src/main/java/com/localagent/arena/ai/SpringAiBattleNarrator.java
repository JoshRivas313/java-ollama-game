package com.localagent.arena.ai;

import com.localagent.agent.ai.OllamaErrors;
import com.localagent.agent.ai.OllamaUsage;
import com.localagent.agent.service.AgentExecutionException;
import com.localagent.agent.service.AgentOptions;
import com.localagent.arena.service.BattleNarratorPort;
import com.localagent.arena.service.NarrationDraft;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Salida estructurada: Gemma cuenta la batalla y la respuesta llega a Java como un OBJETO con campos, no como un párrafo.
 * Usa el cliente SIN herramientas (narrar no debe poder jugar) y el esquema JSON nativo de Ollama, así que la forma
 * siempre es la esperada; que los DATOS sean ciertos lo comprueba el servidor después.
 */
@Component
public class SpringAiBattleNarrator implements BattleNarratorPort {

    private static final PromptTemplate SYSTEM = new PromptTemplate(new ClassPathResource("prompts/battle-summary-system.st"));

    /** Forma de lo que devuelve el modelo; los nombres en español son los que ve en el esquema. */
    record Draft(String ganador, String mejorJugada, String momentoClave, String consejo) {
    }

    private final BeanOutputConverter<Draft> converter = new BeanOutputConverter<>(Draft.class);
    private final ChatClient client;
    private final String baseUrl;
    private final String defaultModel;

    public SpringAiBattleNarrator(@Qualifier("structuringChatClient") ChatClient client,
                                  @Value("${spring.ai.ollama.base-url}") String baseUrl,
                                  @Value("${spring.ai.ollama.chat.options.model}") String defaultModel) {
        this.client = client;
        this.baseUrl = baseUrl;
        this.defaultModel = defaultModel;
    }

    @Override
    public NarrationDraft narrate(String transcript, AgentOptions options) {
        String model = options.model() == null || options.model().isBlank() ? defaultModel : options.model();
        ChatResponse response;
        try {
            response = client.prompt()
                    .system(SYSTEM.render())
                    .user(transcript)   // el registro de la batalla va como mensaje del usuario, nunca dentro de la plantilla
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
            throw new AgentExecutionException("El modelo '" + model + "' no devolvió el resumen en el formato esperado", e);
        }
        if (draft == null) {
            throw new AgentExecutionException("El modelo '" + model + "' no devolvió ningún resumen", null);
        }
        return new NarrationDraft(draft.ganador(), draft.mejorJugada(), draft.momentoClave(), draft.consejo(), model,
                OllamaUsage.of(response));
    }
}
