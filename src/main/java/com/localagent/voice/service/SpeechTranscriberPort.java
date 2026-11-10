package com.localagent.voice.service;

import com.localagent.agent.service.AgentOptions;
import com.localagent.agent.service.ModelReply;

/** Transcribe un audio con el modelo local, sin darle acceso a ninguna herramienta. */
public interface SpeechTranscriberPort {

    /** @return el texto oído y el modelo que realmente lo hizo; el texto puede venir vacío */
    ModelReply transcribe(byte[] wav, AgentOptions options);
}
