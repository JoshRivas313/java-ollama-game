package com.localagent.image.service;

import com.localagent.agent.service.AgentOptions;
import com.localagent.image.service.CreatedImage;
import com.localagent.image.service.ImageStyle;

public interface CreateImageUseCase {

    /** El modelo dibuja en SVG lo que se describe; el servidor reconstruye el dibujo solo con elementos permitidos. No modifica datos. */
    CreatedImage create(String description, AgentOptions options);

    default CreatedImage create(String description, AgentOptions options, ImageStyle style) {
        return create(description, options);
    }
}
