package com.localagent.image.service;

import com.localagent.agent.model.AgentOptions;
import com.localagent.image.dto.CreatedImage;
import com.localagent.image.model.ImageStyle;

public interface CreateImageUseCase {

    /** El modelo dibuja en SVG lo que se describe; el servidor reconstruye el dibujo solo con elementos permitidos. No modifica datos. */
    CreatedImage create(String description, AgentOptions options);

    default CreatedImage create(String description, AgentOptions options, ImageStyle style) {
        return create(description, options);
    }
}
