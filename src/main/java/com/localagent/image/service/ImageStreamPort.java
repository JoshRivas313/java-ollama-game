package com.localagent.image.service;

import com.localagent.agent.model.AgentOptions;
import com.localagent.agent.model.ModelReply;

import java.util.function.Consumer;
import com.localagent.image.model.ImageStyle;

/** Pide al modelo que dibuje en SVG y va entregando lo que escribe a medida que lo escribe. */
public interface ImageStreamPort {

    /**
     * @param onText recibe cada trozo de texto en cuanto el modelo lo produce (en el hilo que llama)
     * @return lo que escribió el modelo completo, SIN verificar, y los tokens si los informó
     */
    ModelReply drawStreaming(String description, AgentOptions options, ImageStyle style, Consumer<String> onText);
}
