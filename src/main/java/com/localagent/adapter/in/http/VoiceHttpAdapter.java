package com.localagent.adapter.in.http;

import com.localagent.adapter.in.http.dto.request.AgentQueryRequest;
import com.localagent.adapter.in.http.dto.response.TranscriptionResponse;
import com.localagent.application.dto.AgentOptions;
import com.localagent.application.port.in.TranscribeAudioUseCase;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/voice")
public class VoiceHttpAdapter {

    private final TranscribeAudioUseCase transcribe;

    public VoiceHttpAdapter(TranscribeAudioUseCase transcribe) {
        this.transcribe = transcribe;
    }

    @Operation(summary = "Transcribir un audio con el modelo local",
            description = "El cuerpo es un archivo WAV (Content-Type: audio/wav, máximo 2 MB: más de un minuto a 16 kHz mono). "
                    + "Devuelve lo que el modelo oyó; solo transcribe, no ejecuta lo que se dice. Puede equivocarse en una "
                    + "palabra, así que el cliente debe mostrarle el texto al usuario antes de enviarlo como pregunta.")
    @PostMapping(value = "/transcribe", consumes = "audio/wav")
    public TranscriptionResponse transcribe(
            @RequestBody(required = false) byte[] audio,   // sin cuerpo llega null y el caso de uso dice "el audio está vacío"
            @RequestParam(required = false)
            @Size(max = 64, message = "el nombre del modelo es demasiado largo")
            @Pattern(regexp = AgentQueryRequest.MODEL_PATTERN, message = "el nombre del modelo tiene un formato inválido") String model) {
        return TranscriptionResponse.from(transcribe.transcribe(audio, new AgentOptions(model, false)));
    }
}
