package com.localagent.image.ai.impl;

import com.localagent.agent.ai.OllamaErrors;
import com.localagent.agent.ai.OllamaUsage;
import com.localagent.agent.model.AgentOptions;
import com.localagent.agent.model.ModelReply;
import com.localagent.common.model.TokenUsage;
import com.localagent.image.model.ImageStyle;
import com.localagent.image.service.ImageStreamPort;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.util.function.Consumer;

/**
 * Dibuja en SVG con Gemma (vía Ollama) y entrega lo que escribe a medida que lo escribe. Usa el cliente SIN herramientas.
 * Lo que devuelve NO es de fiar; quien lo pide lo reconstruye con SvgSanitizer.
 */
@Component
public class ImageStreamPortImpl implements ImageStreamPort {

    private static final PromptTemplate SYSTEM = new PromptTemplate(new ClassPathResource("prompts/draw.st"));

    private final ChatClient client;
    private final String baseUrl;
    private final String defaultModel;

    public ImageStreamPortImpl(@Qualifier("structuringChatClient") ChatClient client,
                               @Value("${spring.ai.ollama.base-url}") String baseUrl,
                               @Value("${spring.ai.ollama.chat.options.model}") String defaultModel) {
        this.client = client;
        this.baseUrl = baseUrl;
        this.defaultModel = defaultModel;
    }

    @Override
    public ModelReply drawStreaming(String description, AgentOptions options, ImageStyle style, Consumer<String> onText) {
        String model = options.model() == null || options.model().isBlank() ? defaultModel : options.model();
        try {
            StringBuilder all = new StringBuilder();
            TokenUsage[] usage = new TokenUsage[1];
            client.prompt()
                    .system(SYSTEM.render() + "\n" + style.instruction())
                    .user(description)
                    .options(OllamaChatOptions.builder().model(model).temperature(0.4).numPredict(ImageDrawerPortImpl.MAX_TOKENS).disableThinking().build())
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
