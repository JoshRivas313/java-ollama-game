package com.localagent.arena.ai;

import com.localagent.agent.ai.OllamaErrors;
import com.localagent.agent.ai.OllamaUsage;
import com.localagent.agent.service.AgentOptions;
import com.localagent.agent.service.ModelReply;
import com.localagent.arena.service.PieceCatalog;
import com.localagent.arena.service.CharacterDesignerPort;
import com.localagent.common.service.TokenUsage;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.function.Consumer;

/**
 * Adaptador de salida: Gemma (vía Ollama) elige piezas de un catálogo (personajes o lugares). Usa el cliente SIN herramientas. La respuesta son siete u ocho líneas
 * cortas, así que un tope de pocos tokens basta y protege de un modelo que se enrolla.
 */
@Component
public class SpringAiCharacterDesigner implements CharacterDesignerPort {

    static final int MAX_TOKENS = 200;

    private final ChatClient client;
    private final String baseUrl;
    private final String defaultModel;

    public SpringAiCharacterDesigner(@Qualifier("structuringChatClient") ChatClient client,
                                     @Value("${spring.ai.ollama.base-url}") String baseUrl,
                                     @Value("${spring.ai.ollama.chat.options.model}") String defaultModel) {
        this.client = client;
        this.baseUrl = baseUrl;
        this.defaultModel = defaultModel;
    }

    @Override
    public ModelReply design(PieceCatalog catalog, String description, AgentOptions options, Consumer<String> onText) {
        String model = options.model() == null || options.model().isBlank() ? defaultModel : options.model();
        try {
            StringBuilder all = new StringBuilder();
            TokenUsage[] usage = new TokenUsage[1];
            client.prompt()
                    .system(catalog.prompt())
                    .user(description)   // la descripción va como mensaje del usuario, nunca dentro del prompt del sistema
                    .options(OllamaChatOptions.builder().model(model).temperature(0.3).numPredict(MAX_TOKENS).disableThinking().build())
                    .stream()
                    .chatResponse()
                    .toIterable()
                    .forEach(chunk -> {
                        String text = OllamaUsage.textOf(chunk);
                        if (text != null && !text.isEmpty()) {
                            all.append(text);
                            onText.accept(text);
                        }
                        TokenUsage u = OllamaUsage.of(chunk);
                        if (u != null) {
                            usage[0] = u;
                        }
                    });
            return new ModelReply(all.toString(), null, model, usage[0]);
        } catch (RuntimeException e) {
            throw OllamaErrors.translate(e, model, baseUrl);
        }
    }
}
