package com.localagent.adapter.out.ai;

import com.localagent.application.dto.AgentIntent;
import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.ModelReply;
import com.localagent.application.dto.ModelStatus;
import com.localagent.application.port.out.AiModelPort;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** El precalentamiento usa la misma ruta que una pregunta (para dejar en caché instrucciones y herramientas) y nunca rompe el arranque. */
class ModelWarmupTest {

    private final List<String> asked = new ArrayList<>();

    private AiModelPort model(boolean fails) {
        return new AiModelPort() {
            public ModelReply ask(String message, AgentOptions options) {
                asked.add(message);
                if (fails) throw new RuntimeException("Connection refused");
                return new ModelReply("Hola", null, "m");
            }
            public AgentIntent classify(String q, String a, AgentOptions o) { return null; }
            public ModelStatus status() { return null; }
        };
    }

    @Test
    void saludaPorLaMismaRutaQueUnaPreguntaYNadaMas() {
        new ModelWarmup(model(false), "gemma4:e2b").warmUp();

        assertEquals(List.of("Hola"), asked, "una sola llamada, sin clasificar la intención");
    }

    @Test
    void siOllamaNoRespondeSoloSeRegistraYNoSeLanzaNada() {
        assertDoesNotThrow(() -> new ModelWarmup(model(true), "gemma4:e2b").warmUp());
        assertEquals(1, asked.size());
    }
}
