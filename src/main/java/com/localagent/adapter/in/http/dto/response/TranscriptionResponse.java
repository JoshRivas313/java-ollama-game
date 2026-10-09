package com.localagent.adapter.in.http.dto.response;

import com.localagent.application.dto.Transcription;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Lo que el modelo oyó en el audio. Puede equivocarse en una palabra: muéstrasela al usuario antes de actuar")
public record TranscriptionResponse(
        @Schema(description = "Texto oído; vacío si el modelo no entendió nada") String text,
        String model,
        long executionTimeMs) {

    public static TranscriptionResponse from(Transcription t) {
        return new TranscriptionResponse(t.text(), t.model(), t.executionTimeMs());
    }
}
