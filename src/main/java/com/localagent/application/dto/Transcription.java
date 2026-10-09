package com.localagent.application.dto;

/**
 * Lo que el modelo oyó en un audio. Es una transcripción SIN verificar: puede oír mal una palabra, por eso quien la usa debe
 * mostrársela al usuario antes de actuar sobre ella.
 *
 * @param text se puede quedar vacío si el modelo no entendió nada
 */
public record Transcription(String text, String model, long executionTimeMs) {
}
