package com.localagent.application.usecase;

import com.localagent.application.config.ModelGate;
import com.localagent.application.config.ModelPolicy;
import com.localagent.application.dto.AgentOptions;
import com.localagent.application.dto.ModelReply;
import com.localagent.application.dto.Transcription;
import com.localagent.application.port.in.TranscribeAudioUseCase;
import com.localagent.application.port.out.SpeechTranscriberPort;
import com.localagent.domain.exception.InvalidAudioException;

/**
 * Transcribe un audio con el modelo local. Usa el mismo turno único del modelo que el agente (un modelo en una laptop
 * atiende una cosa a la vez) y valida el audio antes de tocarlo: el contenido llega del navegador y no es de fiar.
 */
public class TranscribeAudioUseCaseImpl implements TranscribeAudioUseCase {

    /** 16 kHz, mono, 16 bits son unos 32 KB por segundo: 2 MB son más de un minuto, de sobra para una pregunta. */
    public static final int MAX_BYTES = 2_000_000;
    private static final int WAV_HEADER = 44;

    private final SpeechTranscriberPort transcriber;
    private final ModelPolicy modelPolicy;
    private final ModelGate gate;

    public TranscribeAudioUseCaseImpl(SpeechTranscriberPort transcriber, ModelPolicy modelPolicy, ModelGate gate) {
        this.transcriber = transcriber;
        this.modelPolicy = modelPolicy;
        this.gate = gate;
    }

    @Override
    public Transcription transcribe(byte[] wav, AgentOptions options) {
        validate(wav);
        AgentOptions opts = options == null ? AgentOptions.defaults() : options;
        modelPolicy.ensureAllowed(opts.model());   // antes de tocar al modelo
        long start = System.nanoTime();
        ModelReply reply = gate.run(() -> transcriber.transcribe(wav, opts));
        String text = reply.text() == null ? "" : reply.text().strip();
        return new Transcription(text, reply.model(), (System.nanoTime() - start) / 1_000_000);
    }

    private static void validate(byte[] wav) {
        if (wav == null || wav.length == 0) {
            throw new InvalidAudioException("El audio está vacío.");
        }
        if (wav.length > MAX_BYTES) {
            throw new InvalidAudioException("El audio es demasiado grande: el máximo son %d bytes (unos 60 segundos).".formatted(MAX_BYTES));
        }
        if (!isWav(wav)) {
            throw new InvalidAudioException("El audio debe ser un archivo WAV.");
        }
    }

    /** Cabecera RIFF/WAVE: descarta bytes arbitrarios antes de pasárselos al modelo. */
    private static boolean isWav(byte[] b) {
        return b.length > WAV_HEADER && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'A' && b[10] == 'V' && b[11] == 'E';
    }
}
