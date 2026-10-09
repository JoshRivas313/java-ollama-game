package com.localagent.application.port.in;

import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.Transcription;

public interface TranscribeAudioUseCase {

    /** Transcribe un audio WAV con el modelo local. No modifica datos ni ejecuta lo que se dice en el audio. */
    Transcription transcribe(byte[] wav, AgentOptions options);
}
