package com.localagent.adapter.out.ai;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.ollama.api.ThinkOption;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** El precalentamiento es una llamada mínima al modelo configurado y nunca rompe el arranque. */
class ModelWarmupTest {

    private final ChatClient client = mock(ChatClient.class, RETURNS_DEEP_STUBS);
    private final ModelWarmup warmup = new ModelWarmup(client, "gemma4:e2b");

    @Test
    void pideUnSoloTokenSinRazonarAlModeloConfigurado() {
        ArgumentCaptor<OllamaChatOptions> options = ArgumentCaptor.forClass(OllamaChatOptions.class);
        when(client.prompt().user(anyString()).options(options.capture()).call().content()).thenReturn("o");

        warmup.warmUp();

        assertEquals("gemma4:e2b", options.getValue().getModel());
        assertEquals(1, options.getValue().getNumPredict());
        assertEquals(ThinkOption.ThinkBoolean.DISABLED, options.getValue().getThinkOption());
    }

    @Test
    void siOllamaNoResponde_SoloSeRegistraYNoSeLanzaNada() {
        var call = client.prompt().user(anyString()).options(org.mockito.ArgumentMatchers.any(OllamaChatOptions.class)).call();
        doThrow(new RuntimeException("Connection refused")).when(call).content();

        assertDoesNotThrow(warmup::warmUp);
        verify(call).content();
    }
}
