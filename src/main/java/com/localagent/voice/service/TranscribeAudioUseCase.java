package com.localagent.voice.service;

import com.localagent.agent.service.AgentOptions;
import com.localagent.voice.service.Transcription;

public interface TranscribeAudioUseCase {

    /** Transcribe un audio WAV con el modelo local. No modifica datos ni ejecuta lo que se dice en el audio. */
    Transcription transcribe(byte[] wav, AgentOptions options);
}
