package com.localagent.image.ai;

import com.localagent.agent.ai.OllamaErrors;
import com.localagent.agent.ai.OllamaUsage;

import com.localagent.agent.service.AgentOptions;
import com.localagent.agent.service.ModelReply;
import com.localagent.image.service.ImageStyle;
import com.localagent.image.service.ImageDrawerPort;
import com.localagent.image.service.ImageStreamPort;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Adaptador de salida que dibuja en SVG con Gemma (vía Ollama). Usa el cliente SIN herramientas: dibujar no necesita (ni debe
 * poder) tocar la base de datos. Lo que devuelve NO es de fiar; el caso de uso lo reconstruye con SvgSanitizer.
 *
 * <p>El límite de tokens acota el peor caso: a unos 12 tokens por segundo en CPU, 1.800 tokens son unos dos minutos y medio.
 * Un dibujo sencillo ocupa 500-900.
 */
@Component
public class SpringAiImageDrawer implements ImageDrawerPort, ImageStreamPort {

    static final int MAX_TOKENS = 1800;
    private static final PromptTemplate SYSTEM = new PromptTemplate(new ClassPathResource("prompts/draw.st"));

    private final ChatClient client;
    private final String baseUrl;
    private final String defaultModel;

    public SpringAiImageDrawer(@Qualifier("structuringChatClient") ChatClient client,
                               @Value("${spring.ai.ollama.base-url}") String baseUrl,
                               @Value("${spring.ai.ollama.chat.options.model}") String defaultModel) {
        this.client = client;
        this.baseUrl = baseUrl;
        this.defaultModel = defaultModel;
    }

    @Override
    public ModelReply draw(String description, AgentOptions options) {
        return draw(description, options, ImageStyle.ILLUSTRATION);
    }

    @Override
    public ModelReply drawStreaming(String description, AgentOptions options, ImageStyle style, java.util.function.Consumer<String> onText) {
        String model = options.model() == null || options.model().isBlank() ? defaultModel : options.model();
        try {
            StringBuilder all = new StringBuilder();
            com.localagent.common.service.TokenUsage[] usage = new com.localagent.common.service.TokenUsage[1];
            client.prompt()
                    .system(SYSTEM.render() + "\n" + style.instruction())
                    .user(description)
                    .options(OllamaChatOptions.builder().model(model).temperature(0.4).numPredict(MAX_TOKENS).disableThinking().build())
                    .stream()
                    .chatResponse()
                    .toIterable()
                    .forEach(chunk -> {
                        String text = OllamaUsage.textOf(chunk);
                        if (text != null && !text.isEmpty()) {
                            all.append(text);
                            onText.accept(text);
                        }
                        com.localagent.common.service.TokenUsage u = OllamaUsage.of(chunk);
                        if (u != null) {
                            usage[0] = u;
                        }
                    });
            return new ModelReply(all.toString(), null, model, usage[0]);
        } catch (RuntimeException e) {
            throw OllamaErrors.translate(e, model, baseUrl);
        }
    }

    @Override
    public ModelReply draw(String description, AgentOptions options, ImageStyle style) {
        String model = options.model() == null || options.model().isBlank() ? defaultModel : options.model();
        try {
            ChatResponse response = client.prompt()
                    .system(SYSTEM.render() + "\n" + style.instruction())
                    .user(description)   // la descripción va como mensaje del usuario, nunca dentro de la plantilla
                    .options(OllamaChatOptions.builder().model(model).temperature(0.4).numPredict(MAX_TOKENS).disableThinking().build())
                    .call()
                    .chatResponse();
            String text = OllamaUsage.textOf(response);
            return new ModelReply(text == null ? "" : text, null, model, OllamaUsage.of(response));
        } catch (RuntimeException e) {
            throw OllamaErrors.translate(e, model, baseUrl);
        }
    }
}
