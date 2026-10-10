package com.localagent.adapter.out.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.localagent.application.dto.AgentOptions;
import com.localagent.application.port.out.AiModelPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Carga el modelo en memoria al arrancar y le hace evaluar las instrucciones y herramientas del agente. Con el modelo frío la
 * primera pregunta tarda unos 20 s más (medido: 22,9 s frente a 3,1 s), y esa es justo la que ve el público. Cargar el modelo no
 * basta: una llamada mínima dejaba la primera pregunta real en 16 s porque Ollama tenía que evaluar ~1.000 tokens de
 * instrucciones; con la misma ruta que una pregunta (mismas instrucciones y herramientas) esos tokens ya están en caché.
 * Corre aparte, sin retrasar el arranque, y un fallo (Ollama apagado) solo se registra: la aplicación funciona igual.
 */
@Component
@ConditionalOnProperty(name = "agent.warmup.enabled", havingValue = "true")
public class ModelWarmup {

    private static final Logger log = LoggerFactory.getLogger(ModelWarmup.class);

    private final AiModelPort model;
    private final String modelName;

    public ModelWarmup(AiModelPort model, @Value("${spring.ai.ollama.chat.options.model}") String modelName) {
        this.model = model;
        this.modelName = modelName;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        Thread.ofVirtual().name("model-warmup").start(this::warmUp);
    }

    /**
     * Un saludo por la misma ruta que una pregunta: carga el modelo y deja en caché las instrucciones y las herramientas. Un saludo
     * no usa ninguna herramienta, así que no toca la base de datos.
     */
    void warmUp() {
        long start = System.nanoTime();
        try {
            model.ask("Hola", AgentOptions.defaults());
            log.info("Modelo '{}' precalentado en {} ms", modelName, (System.nanoTime() - start) / 1_000_000);
        } catch (RuntimeException e) {
            log.info("No se pudo precalentar el modelo '{}' (¿Ollama apagado?): la primera consulta lo cargará", modelName);
        }
    }
}
