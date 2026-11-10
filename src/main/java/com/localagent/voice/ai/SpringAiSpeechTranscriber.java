package com.localagent.voice.ai;

import com.localagent.agent.ai.OllamaErrors;

import com.localagent.agent.service.AgentOptions;
import com.localagent.agent.service.ModelReply;
import com.localagent.voice.service.SpeechTranscriberPort;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.util.MimeType;

/**
 * Adaptador de salida que transcribe audio con Gemma (vía Ollama). Usa el cliente SIN herramientas: oír un audio no necesita
 * (ni debe poder) tocar la base de datos, y lo que se dice en él se transcribe, no se ejecuta.
 */
@Component
public class SpringAiSpeechTranscriber implements SpeechTranscriberPort {

    private static final PromptTemplate PROMPT = new PromptTemplate(new ClassPathResource("prompts/transcribe.st"));
    private static final MimeType WAV = new MimeType("audio", "wav");

    private final ChatClient client;
    private final String baseUrl;
    private final String defaultModel;

    public SpringAiSpeechTranscriber(@Qualifier("structuringChatClient") ChatClient client,
                                     @Value("${spring.ai.ollama.base-url}") String baseUrl,
                                     @Value("${spring.ai.ollama.chat.options.model}") String defaultModel) {
        this.client = client;
        this.baseUrl = baseUrl;
        this.defaultModel = defaultModel;
    }

    @Override
    public ModelReply transcribe(byte[] wav, AgentOptions options) {
        String model = options.model() == null || options.model().isBlank() ? defaultModel : options.model();
        try {
            String text = client.prompt()
                    .user(u -> u.text(PROMPT.render()).media(WAV, new ByteArrayResource(wav)))
                    .options(OllamaChatOptions.builder().model(model).disableThinking().build())
                    .call()
                    .content();
            return new ModelReply(text == null ? "" : text.strip(), null, model);
        } catch (RuntimeException e) {
            throw OllamaErrors.translate(e, model, baseUrl);
        }
    }
}
