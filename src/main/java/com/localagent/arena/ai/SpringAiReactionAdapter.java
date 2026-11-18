package com.localagent.arena.ai;

import com.localagent.agent.ai.OllamaErrors;
import com.localagent.agent.ai.OllamaUsage;
import com.localagent.agent.service.AgentOptions;
import com.localagent.agent.service.ModelReply;
import com.localagent.arena.service.ReactionPort;
import com.localagent.common.service.TokenUsage;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.function.Consumer;

/** Adaptador de salida: Gemma (vía Ollama) contesta con su jugada en una línea. Cliente SIN herramientas y con un tope de tokens muy bajo. */
@Component
public class SpringAiReactionAdapter implements ReactionPort {

    static final int MAX_TOKENS = 90;

    private final ChatClient client;
    private final String baseUrl;
    private final String defaultModel;

    public SpringAiReactionAdapter(@Qualifier("structuringChatClient") ChatClient client,
                                   @Value("${spring.ai.ollama.base-url}") String baseUrl,
                                   @Value("${spring.ai.ollama.chat.options.model}") String defaultModel) {
        this.client = client;
        this.baseUrl = baseUrl;
        this.defaultModel = defaultModel;
    }

    @Override
    public ModelReply decide(String system, String order, AgentOptions options, Consumer<String> onText) {
        String model = options.model() == null || options.model().isBlank() ? defaultModel : options.model();
        try {
            StringBuilder all = new StringBuilder();
            TokenUsage[] usage = new TokenUsage[1];
            client.prompt()
                    .system(system)
                    .user("El jugador te grita: «" + order + "»")   // la orden va como mensaje del usuario, entre comillas
                    .options(OllamaChatOptions.builder().model(model).temperature(0.1).numPredict(MAX_TOKENS).disableThinking().build())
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
