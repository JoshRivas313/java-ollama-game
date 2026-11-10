package com.localagent.application.port.in;

import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.CreatedImage;
import com.localagent.application.dto.ImageStyle;

public interface CreateImageUseCase {

    /** El modelo dibuja en SVG lo que se describe; el servidor reconstruye el dibujo solo con elementos permitidos. No modifica datos. */
    CreatedImage create(String description, AgentOptions options);

    default CreatedImage create(String description, AgentOptions options, ImageStyle style) {
        return create(description, options);
    }
}
