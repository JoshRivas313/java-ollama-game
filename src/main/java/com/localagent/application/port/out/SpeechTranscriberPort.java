package com.localagent.application.port.out;

import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.ModelReply;

/** Transcribe un audio con el modelo local, sin darle acceso a ninguna herramienta. */
public interface SpeechTranscriberPort {

    /** @return el texto oído y el modelo que realmente lo hizo; el texto puede venir vacío */
    ModelReply transcribe(byte[] wav, AgentOptions options);
}
