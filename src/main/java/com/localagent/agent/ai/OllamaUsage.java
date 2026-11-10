package com.localagent.agent.ai;

import com.localagent.common.service.TokenUsage;
import org.springframework.ai.chat.model.ChatResponse;

/** Tokens que informa el modelo en una respuesta, compartido por todos los adaptadores que lo llaman. */
public final class OllamaUsage {

    private OllamaUsage() {
    }

    /**
     * Spring AI acumula el uso de todas las vueltas de herramientas en la respuesta final. Sin cifras (el modelo no las
     * informó) o con ceros, se devuelve null: mostrar "0 tokens" sería un dato falso.
     */
    public static TokenUsage of(ChatResponse response) {
        if (response == null || response.getMetadata() == null || response.getMetadata().getUsage() == null) {
            return null;
        }
        Integer in = response.getMetadata().getUsage().getPromptTokens();
        Integer out = response.getMetadata().getUsage().getCompletionTokens();
        int prompt = in == null ? 0 : in, completion = out == null ? 0 : out;
        return prompt + completion == 0 ? null : new TokenUsage(prompt, completion);
    }

    public static String textOf(ChatResponse response) {
        return response == null || response.getResult() == null ? null : response.getResult().getOutput().getText();
    }
}
