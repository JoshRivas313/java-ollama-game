package com.localagent.adapter.out.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Carga el modelo en memoria al arrancar. Con el modelo frío la primera pregunta tarda unos 20 s más (medido: 22,9 s frente a
 * 3,1 s), y esa es justo la que ve el público. Corre aparte, sin retrasar el arranque, y un fallo (Ollama apagado) solo se
 * registra: la aplicación funciona igual y el primer uso cargará el modelo como antes.
 */
@Component
@ConditionalOnProperty(name = "agent.warmup.enabled", havingValue = "true")
public class ModelWarmup {

    private static final Logger log = LoggerFactory.getLogger(ModelWarmup.class);

    private final ChatClient client;
    private final String model;

    public ModelWarmup(@Qualifier("structuringChatClient") ChatClient client,
                       @Value("${spring.ai.ollama.chat.options.model}") String model) {
        this.client = client;
        this.model = model;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        Thread.ofVirtual().name("model-warmup").start(this::warmUp);
    }

    /** Una llamada de un solo token: basta para que Ollama cargue el modelo; no usa herramientas ni la base de datos. */
    void warmUp() {
        long start = System.nanoTime();
        try {
            client.prompt().user("ok")
                    .options(OllamaChatOptions.builder().model(model).numPredict(1).disableThinking().build())
                    .call().content();
            log.info("Modelo '{}' precalentado en {} ms", model, (System.nanoTime() - start) / 1_000_000);
        } catch (RuntimeException e) {
            log.info("No se pudo precalentar el modelo '{}' (¿Ollama apagado?): la primera consulta lo cargará", model);
        }
    }
}
