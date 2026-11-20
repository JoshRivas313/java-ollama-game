package com.localagent.image.service;

import com.localagent.agent.model.AgentOptions;
import com.localagent.agent.model.ModelReply;
import com.localagent.image.model.ImageStyle;

/** Pide al modelo local que dibuje en SVG lo que se describe, sin darle acceso a ninguna herramienta. */
public interface ImageDrawerPort {

    /** @return lo que escribió el modelo SIN verificar (puede traer texto alrededor del SVG o un SVG peligroso o roto) */
    ModelReply draw(String description, AgentOptions options);

    default ModelReply draw(String description, AgentOptions options, ImageStyle style) {
        return draw(description, options);
    }
}
