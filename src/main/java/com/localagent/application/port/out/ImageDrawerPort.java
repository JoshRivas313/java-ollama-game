package com.localagent.application.port.out;

import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.ModelReply;

/** Pide al modelo local que dibuje en SVG lo que se describe, sin darle acceso a ninguna herramienta. */
public interface ImageDrawerPort {

    /** @return lo que escribió el modelo SIN verificar (puede traer texto alrededor del SVG o un SVG peligroso o roto) */
    ModelReply draw(String description, AgentOptions options);
}
